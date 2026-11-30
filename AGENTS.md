# AGENTS.md — 面向 AI 代理的操作手册

> 本文件写给在仓库里工作的 AI 代理（CodeBuddy、Claude Code、Cursor 等）。
> 目标：让代理无需询问，仅凭本文件 + README 就能正确理解、构建、测试和修改本仓库。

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
| minichain-common | — | 统一返回、异常、5 类单据状态机 |
| minichain-gateway | 8080 | 静态路由 + 鉴权过滤器 |
| minichain-user | 8101 | JWT 登录、RBAC |
| minichain-product | 8102 | 类目树、SKU |
| minichain-purchase | 8103 | 采购状态机、本地消息表 + MQ 防丢单 |
| minichain-inventory | 8104 | WMS 核心：入库/库位/FEFO 出库/盘点/报损/预警 |
| minichain-report | 8105 | 周转率、趋势、大屏汇总 |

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
- **跑测试**：`mvn test -pl minichain-inventory`（当前唯一有单元测试的模块：`FefoPlannerTest`）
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

## 已知坑（务必先读，避免重复踩）

1. **mybatis-spring 必须 3.0.4**：父 POM 已显式锁定。若降回 2.1.2，Spring Boot 3.2 + Java 21 会报 `Invalid value type for attribute 'factoryBeanObjectType'`，服务启动崩溃。
2. **`@ComponentScan("com.minichain")` 不能删**：各服务启动类靠它扫描 `com.minichain.common` 包，删掉会导致 `GlobalExceptionHandler` 失效、业务异常变成 HTTP 500。
3. **密码是 BCrypt 哈希**：schema.sql 里 admin 密码是 BCrypt 哈希，明文 `admin123`。新增用户必须走 `PasswordUtil.encode`，不要写明文。
4. **MySQL 执行 schema 要用 utf8mb4**：`mysql -uroot --default-character-set=utf8mb4 < sql/schema.sql`，否则中文注释乱码。
5. **数据库 root 密码是本机配置**：各服务 `application.yml` 里已改为实际密码，不要照抄 README 默认的 `root`。

## 安全约束（改认证/权限相关代码前必读）

- 密码：只经 `PasswordUtil`（BCrypt），禁止明文比对或落库
- JWT 密钥：从环境变量 `MINICHAIN_JWT_SECRET` 读，禁止硬编码
- 权限：`@RequiresPermission` + `PermissionAspect`，超级管理员 `*` 通配
- 消费幂等：`consume_record` 表 + `message_id` 唯一索引

## 目录与产物约定

- `sql/`：数据库脚本（schema.sql）
- `scripts/`：一键构建/启动脚本（不要写 Windows 专用 `.bat`，统一 `.sh`）
- `frontend/`：三端前端，各自独立 package.json
- `target/`、`node_modules/`、`.idea/`、`.vscode/`：构建产物或 IDE 配置，**不要提交**（见 .gitignore）

## 收尾提醒

修改代码后：① 跑构建确认不破坏编译；② 若有库存逻辑改动，跑 `FefoPlannerTest`；③ 若改了文档描述过的东西，同步更新 README/AGENTS.md，**不要留过时文档**。
