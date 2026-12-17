# AGENTS.md — minichain-inventory（库存服务）

> 面向 AI 代理的模块规约。本模块是 WMS 核心，代码量最大（约 2,775 行）。

## 定位

库存服务（8104，WMS 核心）：入库、库存流水、仓库/库位、FEFO 出库、盘点、报损、预警。

## 目录与职责

| 目录/类 | 职责 |
| --- | --- |
| `controller/InboundController.java` | 扫码入库、直接入库 |
| `controller/OutboundController.java` | 出库单创建、扫码拣货、复核发货 |
| `controller/InventoryController.java` | 库存查询（按 orgId 隔离） |
| `controller/InventoryLogController.java` | 库存流水台账 |
| `controller/LossController.java` | 报损登记/审批/处理 |
| `controller/StocktakeController.java` | 盘点创建/提交/复核 |
| `controller/WarehouseController.java` | 仓库 CRUD + 库位管理 |
| `controller/LocationController.java` | 库位推荐 + 预警 |
| `service/OutboundService.java` | FEFO 出库核心 |
| `service/InboundService.java` | 入库 + `writeLog` |
| `service/LossReportService.java` | 报损核销 |
| `service/StocktakeService.java` | 盘点差异调整 |
| `service/FefoPlanner.java` | FEFO 纯逻辑（可单测） |
| `service/LocationAllocator.java` + `RuleBasedLocationAllocator.java` | 库位推荐（策略模式） |
| `service/StockAlertService.java` | 低库存/临期/呆滞预警 |
| `util/DistributedLockUtil.java` | SETNX + Lua 分布式锁 |

## 关键约定

1. **库存变更必须持分布式锁**：入库/出库/报损/盘点调整用 `DistributedLockUtil.lock`（SETNX + 唯一 token + Lua 原子释放），`finally` 里 `unlock`。
2. **FEFO/FIFO**：出库走 `FefoPlanner.plan`（先过期先出，无效期退化 FIFO）；无效期 SKU 退化为按入库时间先进先出。
3. **租户隔离**：所有单据（出库/入库收货/报损/盘点）都带 `orgId`，列表过滤 + 操作归属校验（`checkOwnership`），库存查询按 orgId 隔离。
4. **审批人/复核人从 token 取**：报损 `approve`、盘点 `review` 的身份不信任请求体。
5. **库存三维粒度**：SKU + 批次 + 库位 唯一；`qty`(现存量) 与 `lockedQty`(锁定量) 分离，可售 = qty - lockedQty。
6. **写流水**：所有库存变动走 `InboundService.writeLog`（含 orgId），保证审计可追溯。
7. **创建请求用 DTO 白名单**：出库单创建禁止 `convertValue` 直转实体。

## 改动须知

- 改 `FefoPlanner` 纯逻辑后跑 `FefoPlannerTest`；本模块现有 9 个测试类、60 个用例，全量跑 `mvn test -pl minichain-inventory`；
- 改库存扣减逻辑注意分布式锁的 key（`inbound:sku:` / `outbound:sku:` / `loss:sku:`）与解锁；
- 新增单据表务必加 `org_id` 字段；库位（warehouse_location）、预警（alert_record）的 org_id 补录分别在 `sql/location-org-isolation.sql`、`sql/alert-org-isolation.sql`。
