# 架构评审规范

> 新增服务、改状态流转、改 MQ/锁逻辑时加载。评估架构一致性。

## 1. 微服务边界

- 服务拆分与职责对照（不得越界调用对方数据库）：

| 服务 | 端口 | 职责边界 |
| --- | --- | --- |
| gateway | 8080 | 路由 + 鉴权过滤，**不含业务** |
| user | 8101 | 账号/登录/组织/供应商关系/RBAC |
| product | 8102 | SKU/品类/商品档案 |
| purchase | 8103 | 采购单/供应商供货/入库申请 |
| inventory | 8104 | 库存/出入库/报损/盘点/库位 |
| report | 8105 | 数据聚合报表 |

- 跨服务通信走 **MQ 异步 + 本地消息表兜底**，禁止服务间直连数据库（report 直查业务库列为已知待优化项）。
- 前端 vite 代理直连微服务（不走网关），网关仅对外部调用生效。

## 2. 状态机一致性

- 五类单据状态机集中于 `StateMachines`：采购（DRAFT→PENDING_APPROVAL→APPROVED→ORDERED→…）、入库、出库、报损、盘点。
- 新增/修改状态流转必须：更新 `StateMachines` → 更新 `checklist.md` 状态表 → 补对应迁移与测试。
- 禁止在 service 绕过状态机直接 `setStatus`。

## 3. 分布式锁与并发

- 库存类写操作用 `LockUtil`（SETNX + 唯一 token + Lua 原子释放），`try/finally` 释放，锁超时必须设合理 TTL。
- 锁粒度 = `业务:sku:{skuId}`，避免过粗（全库锁）或过细（逐行无意义）。
- FEFO/FIFO 出库、库位分配用策略接口抽象（`FefoPlanner`、`LocationAllocator`），新增策略不改调用方。

## 4. 消息可靠性

- 采购下单写**本地消息表**（与状态变更同事务）→ 发 MQ → 失败由补偿任务重发（5 次置 FAILED）。
- 消费端幂等：`consume_record` + `message_id` 唯一索引，先占位后处理。
- 新增消息类型必须：声明交换机/路由 → 写本地消息 → 补消费幂等。

## 5. 多租户架构

- 租户上下文：登录时 orgId 写入 JWT → `TenantContext` 验签解析 → Controller 取值传 service → SQL 拼 `org_id = ?`。
- 平台超管（orgId=null）看全部；老板/员工看本组织；供应商（supplierId）看本供应商。
- 新增业务表必须考虑是否要挂 org_id / supplier_id，并在迁移脚本同步。

## 6. 评审关注点

- 新服务是否遵循统一启动方式、统一返回结构、统一日志规范。
- 是否引入多余依赖（新 ORM、新 UI 库、重复工具类）破坏现有约定。
