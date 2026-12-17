# AGENTS.md — 面向 AI 代理的操作手册

> 本文件写给在仓库里工作的 AI 代理（CodeBuddy、Claude Code、Cursor 等）。
> 目标：让代理无需询问，仅凭本文件 + README 就能正确理解、构建、测试和修改本仓库。
>
> **规约层级**：本文件是全局规约；各模块另有独立的 `AGENTS.md`（见 `minichain-*/AGENTS.md` 与 `frontend/*/AGENTS.md`）；CodeBuddy 按需加载的规则在 `.codebuddy/rules/`（project/backend/frontend/database）；**评审/工程规范在 `review/`**（code/security/architecture/checklist/scoring-rubric，按需加载）。改具体模块前，先读对应模块的 AGENTS.md；评审或提交前，按需读 `review/` 对应规范。

## 项目是什么

小商品供应链 ERP + WMS 管理平台（MiniChain / 云链）。Spring Cloud 微服务后端 + Vue 3 三端前端，为课程作业与演示用途实现的核心业务骨架。

## 技术栈与版本（以这里为准，不要照抄 README 旧值）

| 项 | 值 |
| --- | --- |
| JDK | 21（`java.version` 编译目标设为 17，Java 21 运行） |
| Spring Boot | **3.2.12**（不是 3.2.5） |
| Spring Cloud | 2023.0.1 |
| MyBatis-Plus | 3.5.7 |
| mybatis-spring | **3.0.4**（必须显式锁定，见「已知坑」） |
| MySQL | 8.x |
| Redis / RabbitMQ | 本地默认 localhost 端口 6379 / 5672 |
| 前端 | Vue 3 + Vite + JavaScript（不用 TypeScript） |
| Node | ≥ 18（本机 22） |

## 模块与端口

| 模块 | 端口 | 职责 |
| --- | --- | --- |
| minichain-common | — | 统一返回、异常、5 类单据状态机、TenantContext（多租户）、JwtTokenVerifier（JWT 验签） |
| minichain-gateway | 8080 | 静态路由 + 鉴权过滤器（完整 JWT 验签） |
| minichain-user | 8101 | JWT 登录、RBAC、老板/供应商自助注册 |
| minichain-product | 8102 | 类目树、SKU（按组织隔离） |
| minichain-purchase | 8103 | 采购状态机、供应商绑定关系、对账、本地消息表 + MQ 防丢单 |
| minichain-inventory | 8104 | WMS 核心：入库/库存流水/仓库库位/FEFO 出库/盘点/报损/预警 |
| minichain-report | 8105 | 周转率、趋势、大屏汇总、供货统计 |

前端：web-admin(5173) / web-supplier(5174) / web-pda(5175)。

## 快速开始（一条命令）

```bash
# 一键构建 + 跑测试 + 静态检查（详见 scripts/ 目录）
./scripts/build.sh

# 一键启动全部后端服务
./scripts/start-backend.sh

# 前端（三端各自）
cd frontend/web-admin && npm install && npm run dev
```

## 构建、测试、检查（必须遵守）

- **构建**：`mvn clean install -DskipTests`（首次需配置阿里云镜像，见 README）
- **跑测试**：`mvn test -pl minichain-inventory` 与 `mvn test -pl minichain-purchase`（两个模块各有 60 个单元测试用例，含 FefoPlanner / OutboundService / InboundService / StockAlertService 等）
- **检查**：后端用 Maven 编译期检查；前端统一用 `npm run lint`（ESLint），格式用 Prettier
- 提交前至少跑一次构建，保证 `mvn clean install` 通过

## 代码约定（一致性 = 代理就绪的核心）

1. **统一返回**：所有 Controller 返回 `com.minichain.common.Result`，分页返回 `PageResult`；成功 `code=0`，业务失败抛 `BizException`
2. **异常处理**：业务异常抛 `BizException`，由 `GlobalExceptionHandler`（在 common 包）统一转成 `{code, message}`；**不要**在 Controller 里 try-catch 吞掉
3. **实体**：统一 `id`(Long 雪花) + `createTime`/`updateTime`(LocalDateTime)，MyBatis-Plus 注解 `@TableName`/`@TableId`
4. **状态流转**：单据状态用 `StateMachines` 里的枚举，采购单流转必须走 `checkPurchaseTransition` 校验，**不要**直接 set 状态
5. **数据库访问只有一种写法**：MyBatis-Plus 的 `BaseMapper` + `Wrappers.lambdaQuery()`，**不要**直连 JDBC、不要手写第二种 ORM
6. **变量命名**：统一 camelCase（`userId`、`skuId`），**不要**混用 `user_id`、`uid`
7. **前端**：统一走 `src/utils/request.js` 封装的 axios（baseURL `/api`，自动带 token），**不要**直接 `import axios` 裸调

## 关键架构设计（改这些地方前先读懂）

- **状态机**：`minichain-common/.../StateMachines.java`
- **消息防丢单**：`minichain-purchase` 的 `LocalMessage` + `LocalMessageCompensation`（30s 补偿）+ `ConsumeRecordService` 幂等
- **分布式锁防超卖**：`minichain-inventory` 的 `DistributedLockUtil`（SETNX + Lua）
- **FEFO 出库**：`FefoPlanner`（纯逻辑，可单测）+ `OutboundService`
- **智能库位**：`LocationAllocator` 接口 + `RuleBasedLocationAllocator`（策略模式）
- **多租户隔离**：`minichain-common/.../TenantContext.java` + `JwtTokenVerifier.java`。**重要（V1.3 安全加固后）**：`TenantContext` 已改为先通过 `JwtTokenVerifier` 验签（签名 + 过期）再读 claims，不再裸读 Base64 payload。密钥统一从环境变量 `MINICHAIN_JWT_SECRET` 读取。所有按租户/供应商隔离的查询与单据操作，都要在 Controller 里 `TenantContext.getOrgId(authorization)` 取值后传给 mapper/service 做过滤与归属校验（orgId 为 null = 平台超管看全部）；**单据操作（审批/下单/拣货/发货/报损/盘点）必须校验归属，防 IDOR**
- **供应商多对多**：`supplier` 表 + `org_supplier` 中间表；`SupplierRelationController` 负责老板绑定/解绑

## 已知坑（务必先读，避免重复踩）

1. **mybatis-spring 必须 3.0.4**：父 POM 已显式锁定。若降回 2.1.2，Spring Boot 3.2 + Java 21 会报 `Invalid value type for attribute 'factoryBeanObjectType'`，服务启动崩溃。
2. **`@ComponentScan("com.minichain")` 不能删**：各服务启动类靠它扫描 `com.minichain.common` 包，删掉会导致 `GlobalExceptionHandler` 失效、业务异常变成 HTTP 500。
3. **密码是 BCrypt 哈希**：schema.sql 里 admin 密码是 BCrypt 哈希，明文 `admin123`。新增用户必须走 `PasswordUtil.encode`，不要写明文。
4. **MySQL 执行 schema 要用 utf8mb4**：`mysql -uroot --default-character-set=utf8mb4 < sql/schema.sql`，否则中文注释乱码。
5. **数据库 root 密码是本机配置**：各服务 `application.yml` 里已改为实际密码，不要照抄 README 默认的 `root`。
6. **MyBatis 注解 SQL 里的日期参数不能传空字符串**：`DATE(create_time) >= ''` 会报 `Incorrect DATE value: ''`。动态日期过滤必须用 `<script>` + `<if test='xxx != null and xxx != ""'>` + `@Param`，不要直接拼空串。
7. **启动 java 服务必须用「前台命令 + run_in_background」**：Windows 下用 `java -jar xxx.jar &` 会把进程随 shell 终止带走；正确做法是直接 `java -jar xxx.jar` 交给后台任务管理器运行。
8. **前端 vite 代理是直连微服务**（不走 8080 网关），rewrite 规则去掉 `/api/{service}` 前缀。改前端请求路径时，注意 Controller 的 `@RequestMapping` 前缀 + 方法路径要和 rewrite 后的结果对齐。
9. **编译 jar 前先停掉对应服务进程**：正在运行的 java 进程会锁住 target 下的 jar，导致 `mvn package` 报文件被占用。
10. **JWT 验签已下沉到 common**：网关和业务服务统一用 `JwtTokenVerifier` / `TenantContext` 验签，密钥读 `MINICHAIN_JWT_SECRET`。**不要再写裸 Base64 解码 payload 的代码**，也不要在各服务重复造 JWT 解析轮子。
11. **单据操作必须带归属校验**：采购单（submit/approve/placeOrder/arrive/cancel）、出库（pick/ship）、报损（approve/process）、盘点（submit/review）都已在 service/controller 里做 `orgId` 归属校验。新增单据操作接口时，务必沿用 `mustGetOwned` / `checkOwnership` 模式，否则会重新引入 IDOR。
12. **创建接口用 DTO 白名单**：`PurchaseOrderController.create`、`OutboundController.create` 已改为专用 DTO 白名单赋值，orgId/status 由服务端决定。**禁止再用 `ObjectMapper().convertValue` 把请求 Map 直接转实体**（可注入敏感字段）。
13. **DB 密码 / JWT 密钥走环境变量**：各服务 `application.yml` 的 datasource 已改为 `${DB_PASSWORD:...}` 占位，SQL 日志用 `${SQL_LOG:...}` 控制。生产部署必须注入 `DB_PASSWORD`、`MINICHAIN_JWT_SECRET`，并轮换历史泄露的默认密码。

## 数据库表（26 张基础表 + 多租户扩展）

- 基础 26 张表见 `sql/schema.sql`。
- 多租户扩展表：`org`（组织）、`warehouse`（仓库）、`supplier`（供应商）、`org_supplier`（组织-供应商多对多）。
- 加字段：`sku.org_id`、`inventory.org_id`、`inventory_log.org_id`、`purchase_order.org_id`、`warehouse_location.warehouse_id`、`sys_user.user_type`、`sys_user.supplier_id`。
- 安全加固加字段（V1.3）：`outbound_order.org_id`、`inbound_receipt.org_id`、`loss_report.org_id`、`stocktake_order.org_id`、`purchase_order.creator_id`、`purchase_order.approver_id`。
- 租户隔离补齐加字段（V1.4）：`warehouse_location.org_id`（库位，修复库位推荐跨组织越权）、`alert_record.org_id`（库存预警）。
- 迁移脚本：`sql/multi-tenant-migration.sql`、`sql/supplier-multi-tenant.sql`、`sql/security-hardening.sql`、`sql/location-org-isolation.sql`、`sql/alert-org-isolation.sql`、`sql/backfill-received-inventory.sql`。

## 安全约束（改认证/权限相关代码前必读）

- 密码：只经 `PasswordUtil`（BCrypt），禁止明文比对或落库
- JWT 密钥：从环境变量 `MINICHAIN_JWT_SECRET` 读，禁止硬编码；验签统一走 `common` 的 `JwtTokenVerifier`（签名 + 过期校验）
- 权限：`@RequiresPermission` + `PermissionAspect`，超级管理员 `*` 通配
- 租户隔离：所有业务查询与单据操作按 `orgId` 过滤 + 归属校验（orgId=null 为平台超管）；单据操作防 IDOR
- 职责分离：采购单提交人 ≠ 审批人（`creator_id` / `approver_id`），审批人身份从 token 取而非请求体
- 消费幂等：`consume_record` 表 + `message_id` 唯一索引

## 目录与产物约定

- `sql/`：数据库脚本（`schema.sql` 基础 26 表 + `multi-tenant-migration.sql` + `supplier-multi-tenant.sql` + `security-hardening.sql` + `location-org-isolation.sql` + `alert-org-isolation.sql` + `backfill-received-inventory.sql` + `test-data-10-cases.sql`）
- `scripts/`：Linux/macOS 一键构建/启动脚本（`build.sh`、`start-backend.sh`）
- 根目录 `start.bat` / `stop.bat`：Windows 一键启动/停止脚本（GBK 编码，改中文提示时注意别破坏编码）
- `frontend/`：三端前端，各自独立 package.json
- `target/`、`node_modules/`、`.idea/`、`.vscode/`：构建产物或 IDE 配置，**不要提交**（见 .gitignore）

## 工作流程约束（必须遵守）

1. **不要擅自上传 GitHub**：只在用户明确要求「上传/推送/提交到 GitHub」之后，才执行 `git push` 或 `gh` 相关发布操作。默认只做本地提交（`git commit`），不做远程推送。
2. **权限不够先提问**：遇到权限不足、无法访问、被安全策略拦截、缺少凭据等无法自行解决的情况时，**不要反复重试或绕过**，应立即向用户说明情况并发出提问，等用户决策后再继续。
3. **先解释原因再给办法**：用户提问（尤其报错、异常、失败类问题）时，先说明问题的原因/根因，再给出解决办法，不要一上来直接抛解决方案。

## 收尾提醒

修改代码后：① 跑构建确认不破坏编译；② 若有库存逻辑改动，跑 `FefoPlannerTest`；③ 若改了文档描述过的东西，同步更新 README/AGENTS.md，**不要留过时文档**。
