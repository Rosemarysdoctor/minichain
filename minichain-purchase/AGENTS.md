# AGENTS.md — minichain-purchase（采购服务）

> 面向 AI 代理的模块规约。

## 定位

采购服务（8103）：采购单状态机、审批、供应商绑定关系、对账、本地消息表 + MQ 防丢单。

## 目录与职责

| 目录/类 | 职责 |
| --- | --- |
| `controller/PurchaseOrderController.java` | 采购单创建/提交/审批/下单/到货/取消/分页 |
| `controller/SupplierController.java` | 供应商列表、入库申请、对账（按 supplierId 隔离） |
| `controller/SupplierRelationController.java` | 老板绑定/解绑供应商（org_supplier 多对多） |
| `controller/InboundController.java` | 商户端入库单管理：待收货列表、确认收货（推进采购单 + 真正写入库存/流水） |
| `service/PurchaseOrderService.java` | 采购状态机 + 到货生成入库单 + 本地消息 |
| `service/FlowableApprovalService.java` | 审批流骨架（预留） |
| `service/LocalMessageService.java` | 本地消息表（先落库后发送） |
| `service/ConsumeRecordService.java` | 消费幂等 |
| `service/InventorySyncService.java` | 库存同步（跨服务直查同库，写 inventory + inventory_log） |
| `task/LocalMessageCompensation.java` | 30s 补偿重发 |
| `consumer/InventoryMessageConsumer.java` | MQ 消费 |

## 关键约定

1. **状态机**：采购单流转必须走 `StateMachines.checkPurchaseTransition`，不要直接 set 状态。
2. **防 IDOR**：单据操作（submit/approve/placeOrder/arrive/cancel）都要 `mustGetOwned(id, orgId)` 校验归属，orgId 为 null（超管）才放行全部。
3. **职责分离**：审批人从 token 取，且 `approverId != creatorId`（自提自批会被拒）。
4. **防丢单**：下单写本地消息表（与状态变更同事务）→ 发 MQ；发送失败由补偿任务重发 5 次置 FAILED。
5. **消费幂等**：`consume_record` + `message_id` 唯一索引，`tryConsume` 先占位后处理。
6. **供应商身份防伪造**：入库申请/对账从 token 取 `supplierId`，不信任请求体传的 supplierId。
7. **创建请求用 DTO 白名单**：禁止 `ObjectMapper().convertValue` 把 Map 直转实体（防字段注入）。

## 改动须知

- 改状态机枚举需同步 common 的 `StateMachines`；
- 改 MQ 消息结构需同步 consumer 与 routing key；
- 供应商绑定关系走 `org_supplier` 中间表，联合唯一 `(org_id, supplier_id)`。
