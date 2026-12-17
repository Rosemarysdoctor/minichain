# 小商品供应链 ERP + WMS 管理平台（MiniChain / 云链）

基于《需求规格说明书 V1.2》实现的 Spring Cloud 后端 + Vue 3 三端工程，含完整核心业务代码与多租户数据隔离。

## 一、工程结构

```
小商品供应链/
├── pom.xml                  # Maven 父工程（Spring Boot 3.2.12 + Spring Cloud 2023.0.1）
├── minichain-common/        # 公共模块：Result、PageResult、BizException、全局异常、单据状态机、TenantContext
├── minichain-gateway/       # API 网关（8080）：静态路由 + 鉴权过滤器
├── minichain-user/          # 用户服务（8101）：JWT 登录、RBAC、老板/供应商自助注册
├── minichain-product/       # 商品服务（8102）：类目树、SKU（批次/效期/一品多码、按组织隔离）
├── minichain-purchase/      # 采购服务（8103）：状态机、审批、供应商绑定关系、对账、本地消息表 + MQ 防丢单
├── minichain-inventory/     # 库存服务（8104，WMS 核心）：入库、库存流水、仓库/库位、FEFO 出库、商户端出库管理、盘点、报损、预警
├── minichain-report/        # 报表服务（8105）：周转率、出入库趋势、大屏汇总（按组织隔离）、供货统计
├── sql/schema.sql           # 基础建表脚本 + 初始化数据
├── sql/multi-tenant-migration.sql   # 多租户（组织/仓库）迁移脚本
├── sql/supplier-multi-tenant.sql    # 供应商多对多改造脚本
├── sql/security-hardening.sql       # 安全加固迁移脚本（出入库/报损/盘点 org_id + 采购单职责分离字段）
├── sql/location-org-isolation.sql   # 库位表补 org_id 租户隔离（修复库位推荐跨组织越权）
├── sql/alert-org-isolation.sql      # 库存预警表补 org_id 租户隔离
├── sql/backfill-received-inventory.sql # 历史已收货数据补录库存（修复确认收货不增库存断层）
├── sql/test-data-10-cases.sql       # 10 个业务场景测试数据
├── research.md              # RePPIT 调研文档（出库 FEFO 核心功能）
├── proposal.md              # RePPIT 方案文档（V1.1，含缺陷修订）
├── plan.md                  # RePPIT 计划文档
├── test.md                  # RePPIT 测试文档（含缺陷 D1 修复闭环）
└── frontend/
    ├── web-admin/           # 商户管理后台（Element Plus + ECharts，5173）
    ├── web-supplier/        # 供应商端（Element Plus，5174）
    └── web-pda/             # 仓库 PDA 端（Vant 4，5175）
```

## 二、核心设计与 SRS 对照

| SRS 章节          | 实现位置                                                                                                     |
| --------------- | -------------------------------------------------------------------------------------------------------- |
| 4.2 单据状态机       | `minichain-common/.../StateMachines.java`：5 类单据状态枚举 + 采购单流转校验                                            |
| 6.1 消息防丢单       | `minichain-purchase/.../LocalMessage` + `LocalMessageCompensation`（30s 补偿重发，5 次置 FAILED）+ RabbitMQ 发布/消费 |
| 6.2 分布式锁防超卖     | `minichain-inventory/.../DistributedLockUtil`（SETNX + Lua 释放），入库/出库全程持锁                                  |
| 3.5 IM-02 智能库位  | `LocationAllocator` 接口 + `RuleBasedLocationAllocator`（品类分区 + 容量 + 热度评分）                                  |
| 4.3 FEFO/FIFO   | `OutboundService`：先过期先出，无效期退化按先进先出                                                                       |
| 3.5 IM-07 异常报损  | `LossReportService`（破损/过期/短少，状态机核销库存）                                                                    |
| 3.7 DS-01 库存预警  | `StockAlertService`：低库存 / 临期 / 呆滞三类定时扫描                                                                  |
| 2.3 RBAC        | `minichain-user`：5 张权限表 + JWT + `@RequiresPermission` 切面骨架                                               |
| 3.6 SP-03 对账/统计 | `minichain-report`：周转率、趋势、大屏汇总接口                                                                         |

## 二点五、多租户数据隔离与供应商关系模型

系统支持**多组织（多租户）数据隔离**，并建立**老板 ↔ 供应商**的多对多供货关系。

### 组织（org）模型

```
组织 org（一个老板 = 一个租户）
  └─ 仓库 warehouse（一个老板可建 N 个仓库）
       └─ 库位 warehouse_location（挂 warehouse_id）
            └─ 库存 inventory（通过库位归属仓库）
```

- **隔离机制**：登录时把 `orgId` 写入 JWT；各微服务通过 `TenantContext.getOrgId(authorization)` 从 token 验签后解出 orgId（`common` 的 `JwtTokenVerifier` 统一做签名 + 过期校验），SQL 自动拼接 `org_id = ?` 过滤，单据操作（审批/下单/拣货/发货/报损/盘点）额外做归属校验防 IDOR。
- **权限模型**：普通用户严格按 org 隔离；`admin`（`org_id` 为空）是平台超管，可查看全部数据。
- **角色类型**（`sys_user.user_type`）：`ADMIN`（超管）/ `OWNER`（老板）/ `STAFF`（员工）/ `SUPPLIER`（供应商）。

### 供应商（supplier）多对多关系

```
供应商 supplier（独立主体，可自助注册 N 个）
   ↕  多对多（org_supplier 中间表）
老板 org（组织/租户）

一个供应商可服务多个老板，一个老板可绑定多个供应商。
一对一、一对多 都是多对多的特例，天然支持。
```

- **供应商自助注册**：`POST /user/supplier/register`（建 supplier + SUPPLIER 账号），供应商端登录页有注册入口。
- **老板绑定供应商**：`SupplierRelationController` 提供 `/supplier/relation/list|pool|bind|unbind`。
- **供应商端数据隔离**：入库申请、对账单、供货统计均按「当前登录供应商的 `supplierId`」过滤，只看到自己名下的供货数据。

### 注册与登录

- 老板自助注册：`POST /user/register`（自动建组织 + 默认仓库 + 老板账号）。
- 供应商自助注册：`POST /user/supplier/register`（自动建供应商 + 供应商账号）。
- 登录统一走 `POST /user/login`，返回 `token` 及 `orgId` / `userType` / `supplierId` 等字段。

## 三、环境与启动

后端依赖：JDK 21（编译目标 17）、Maven 3.8+、MySQL 8、Redis、RabbitMQ

> 面向 AI 代理的完整操作手册见 **`AGENTS.md`**（技术栈版本、代码约定、已知坑、安全约束）。

**一键启动（Windows，双击即可）**：

```
start.bat    # 一键启动 6 个后端 + 3 个前端（各服务独立窗口）
stop.bat     # 一键停止全部服务
```

**一键脚本（Linux/macOS）**：

```bash
./scripts/build.sh            # 编译 + 跑测试 + 装前端依赖
./scripts/start-backend.sh    # 一键启动全部 6 个后端服务
```

**手动方式**：

```bash
# 1. 初始化数据库（务必指定 utf8mb4，否则中文注释乱码）
mysql -uroot --default-character-set=utf8mb4 -p < sql/schema.sql
# 1.1 依次执行增量迁移脚本（多租户 + 供应商多对多 + 安全加固 + 租户隔离补齐）
mysql -uroot --default-character-set=utf8mb4 -p < sql/multi-tenant-migration.sql
mysql -uroot --default-character-set=utf8mb4 -p < sql/supplier-multi-tenant.sql
mysql -uroot --default-character-set=utf8mb4 -p < sql/security-hardening.sql
mysql -uroot --default-character-set=utf8mb4 -p < sql/location-org-isolation.sql
mysql -uroot --default-character-set=utf8mb4 -p < sql/alert-org-isolation.sql
# 1.2 （可选）插入 10 个业务场景测试数据
mysql -uroot --default-character-set=utf8mb4 -p < sql/test-data-10-cases.sql

# 2. 修改各服务 application.yml 中的数据库/Redis/MQ 连接信息（默认 localhost）

# 3. 编译并启动（各服务可独立启动）
mvn clean install -DskipTests
mvn spring-boot:run -pl minichain-gateway
mvn spring-boot:run -pl minichain-user
# ... 其余服务同理

# 前端（三端各自独立）
cd frontend/web-admin && npm install && npm run dev     # http://localhost:5173
cd frontend/web-supplier && npm install && npm run dev  # http://localhost:5174
cd frontend/web-pda && npm install && npm run dev       # http://localhost:5175
```

默认管理员：`admin / admin123`（密码已 BCrypt 加密存储，见 schema.sql 初始化数据）。**该口令为公开的初始化默认值，属弱口令，首次登录后务必立即修改；生产/演示环境严禁保留默认口令。**

## 四、API 路径约定

前端请求 `/api/{service}/xxx`，开发环境由 Vite 代理转发至对应微服务（8101–8105）并去掉前缀；生产环境经网关 8080 统一接入。统一返回结构 `{ code, message, data }`，`code === 0` 成功。

### 新增接口速览

| 接口 | 服务 | 说明 |
| --- | --- | --- |
| `POST /user/register` | user | 老板自助注册（建组织 + 默认仓库 + 账号） |
| `POST /user/supplier/register` | user | 供应商自助注册（建供应商 + 账号） |
| `GET /inventory/log/page` | inventory | 库存流水台账（SKU/类型/单号/时间筛选） |
| `GET /warehouse/list` 等 | inventory | 仓库 CRUD + 库位管理 |
| `DELETE /warehouse/locations/{id}` | inventory | 删除库位（校验库位下无库存） |
| `PUT /warehouse/locations/{id}/status` | inventory | 停用/启用库位 |
| `GET /location/recommend` | inventory | 库位智能推荐（按组织隔离） |
| `GET /location/alerts` | inventory | 库存预警查询（低库存/临期/呆滞，富字段视图） |
| `POST /location/alerts/{id}/handle` | inventory | 处理预警（标记已处理） |
| `POST /outbound/create` | inventory | 创建出库单 |
| `GET /outbound/page` | inventory | 出库单分页列表（商户端出库管理） |
| `POST /outbound/{id}/pick` | inventory | 扫码拣货（FEFO 分配 + 锁定库存） |
| `POST /outbound/{id}/ship` | inventory | 复核发货（扣减库存） |
| `POST /inbound/{id}/confirm` | purchase | 商户确认收货（推进采购单 + 真正写入库存/流水） |
| `GET /supplier/list` | purchase | 供应商列表（真实 supplier 表） |
| `GET /supplier/relation/list` 等 | purchase | 老板绑定/解绑供应商 |
| `GET /statement/page` | purchase | 供应商对账单（按 supplierId 隔离） |
| `GET /supply-stats` | report | 供货统计（按 supplierId 隔离） |
| `GET /dashboard` | report | 数据大屏汇总（按组织隔离） |

## 五、安全与健壮性（已落地）

- **密码加密**：登录与新增用户均走 `PasswordUtil`（BCrypt），数据库不存明文；
- **JWT 验签**：`common` 的 `JwtTokenVerifier` 统一做签名 + 过期校验，网关与各业务服务共用；密钥从 `MINICHAIN_JWT_SECRET` 环境变量读取，本地仅占位默认值，生产必须注入；
- **网关完整鉴权**：`AuthGlobalFilter` 对非白名单路径做完整 JWT 验签，白名单精确匹配（防前缀误放行）；
- **租户隔离 + 防 IDOR**：业务查询按 `orgId` 过滤，单据操作（采购审批/下单、出入库、报损、盘点）做归属校验，防跨组织操作；
- **职责分离**：采购单记录提交人/审批人（`creator_id`/`approver_id`），审批人从 token 取且不得与提交人相同；
- **数据库密码环境变量化**：各服务 `application.yml` 改用 `${DB_PASSWORD:...}` 占位，SQL 日志受 `${SQL_LOG}` 控制（生产可关闭）；
- **权限校验**：`PermissionAspect` 支持超级管理员 `*` 通配放行、`xxx:*` 前缀匹配，401/403 语义区分；
- **消费幂等**：`consume_record` 表 + `message_id` 唯一索引，`ConsumeRecordService.tryConsume` 先占位后处理，防重复消费。

> 生产部署前务必：① 轮换数据库密码并注入 `DB_PASSWORD`；② 注入随机 `MINICHAIN_JWT_SECRET`（≥32 字节）；③ 用 `git filter-repo`/BFG 清理 git 历史中的默认密码；④ 下游服务仅监听内网地址，杜绝绕过网关直连。

## 六、预留扩展点（TODO）

- **Nacos 注册中心**：网关路由已留 `lb://` 注释，接入后替换静态 uri；
- **Flowable 审批流**：`FlowableApprovalService` 骨架已就位（pom 依赖已注释并标注接入步骤），当前审批为直接状态流转；
- **Excel 导入**：SKU 批量导入 `POST /product/import` 占位；
- **权限缓存**：`PermissionAspect` 权限查询目前直接查库，正式可加 Redis 缓存；
- **登录防护**：登录接口可加图形验证码与防暴力破解限流；
- **跨服务聚合**：report 服务目前直查业务库（骨架简化），正式应走数据聚合服务或各服务 API。

> 本工程为课程作业项目，已完成核心业务逻辑（状态机、分布式锁、FEFO、库位分配、本地消息表）与多租户/供应商关系模型的实现，并经过全量编译与接口联调验证。安全加固已落地：JWT 完整验签（网关 + common 下沉）、租户隔离与单据 IDOR 修复、职责分离、数据库密码环境变量化，适合评阅与后续开发使用。
