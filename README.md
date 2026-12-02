# 小商品供应链 ERP + WMS 管理平台（MiniChain / 云链）

基于《需求规格说明书 V1.2》实现的 Spring Cloud 后端 + Vue 3 三端工程骨架，含核心业务代码。

## 一、工程结构

```
小商品供应链/
├── pom.xml                  # Maven 父工程（Spring Boot 3.2.12 + Spring Cloud 2023.0.1）
├── minichain-common/        # 公共模块：Result、PageResult、BizException、全局异常、单据状态机
├── minichain-gateway/       # API 网关（8080）：静态路由 + 鉴权过滤器
├── minichain-user/          # 用户服务（8101）：JWT 登录、RBAC 权限
├── minichain-product/       # 商品服务（8102）：类目树、SKU（批次/效期/一品多码）
├── minichain-purchase/      # 采购服务（8103）：状态机、多级审批、本地消息表 + MQ 防丢单
├── minichain-inventory/     # 库存服务（8104，WMS 核心）：扫码入库、智能库位、FEFO 出库、盘点、报损、预警
├── minichain-report/        # 报表服务（8105）：周转率、出入库趋势、大屏汇总
├── sql/schema.sql           # 26 张表建表脚本 + 初始化数据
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

默认管理员：`admin / admin123`（密码已 BCrypt 加密存储，见 schema.sql 初始化数据）。

## 四、API 路径约定

前端请求 `/api/{service}/xxx`，开发环境由 Vite 代理转发至对应微服务（8101–8105）并去掉前缀；生产环境经网关 8080 统一接入。统一返回结构 `{ code, message, data }`，`code === 0` 成功。

## 五、安全与健壮性（已落地）

- **密码加密**：登录与新增用户均走 `PasswordUtil`（BCrypt），数据库不存明文；
- **JWT 密钥环境变量化**：`JwtConfig` 从 `MINICHAIN_JWT_SECRET` 读取，本地仅占位默认值，生产必须注入；
- **权限校验**：`PermissionAspect` 支持超级管理员 `*` 通配放行、`xxx:*` 前缀匹配，401/403 语义区分；
- **消费幂等**：`consume_record` 表 + `message_id` 唯一索引，`ConsumeRecordService.tryConsume` 先占位后处理，防重复消费。

## 六、预留扩展点（TODO）

- **Nacos 注册中心**：网关路由已留 `lb://` 注释，接入后替换静态 uri；
- **Flowable 审批流**：`FlowableApprovalService` 骨架已就位（pom 依赖已注释并标注接入步骤），当前审批为直接状态流转；
- **Excel 导入**：SKU 批量导入 `POST /product/import` 占位；
- **权限缓存**：`PermissionAspect` 权限查询目前直接查库，正式可加 Redis 缓存；
- **登录防护**：登录接口可加图形验证码与防暴力破解限流；
- **跨服务聚合**：report 服务目前直查业务库（骨架简化），正式应走数据聚合服务或各服务 API。

> 本工程为课程作业骨架，未经完整编译与联调验证；核心业务逻辑（状态机、分布式锁、FEFO、库位分配、本地消息表）已按 SRS 完整实现，安全与健壮性基础项（密码加密、JWT 环境变量、权限校验、消费幂等）已补齐，适合评阅与后续开发使用。
