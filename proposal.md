# Proposal · 方案文档

## 扫码出库（FEFO 批次分配）——小商品供应链 ERP + WMS 管理平台

| 项目 | 内容 |
| --- | --- |
| 文档类型 | RePPIT 第二步：方案（Proposal） |
| 方案对象 | minichain-inventory 出库核心功能（OutboundService + FefoPlanner） |
| 版本 / 日期 | V1.1 / 2026-11-18（V1.0 初稿 → 测试后修订：新增跨批次分配明细设计） |

---

## 一、功能概述

作业人员通过 PDA 按出库单扫码拣货，系统按 **FEFO（先过期先出）** 自动分配批次并锁定库存；复核后发货扣减库存。目标：

- 消灭凭经验拣货，临期批次优先出清；
- 并发出库**零超发**；
- 批次分配全程留痕（InventoryLog），支持追溯。

## 二、总体方案

### 2.1 两阶段库存模型

```
可售量 = qty(现存量) - lockedQty(锁定量)

拣货（scanPick）: lockedQty += n          状态: WAIT_PICK → PICKING（拣完 → WAIT_REVIEW）
发货（ship）    : qty -= n, lockedQty -= n 状态: WAIT_REVIEW → SHIPPED
```

### 2.2 出库单状态机（SRS 4.2）

```
待拣货(WAIT_PICK) → 拣货中(PICKING) → 待复核(WAIT_REVIEW) → 已发货(SHIPPED) / 已取消(CANCELLED)
```

scanPick 仅允许 WAIT_PICK / PICKING 状态进入；ship 仅允许 WAIT_REVIEW。

### 2.3 FEFO 分配算法（FefoPlanner，纯逻辑）

```
输入：该 SKU 可用量>0 的批次列表 batches、需分配数量 qty
1. 排序：expiryDate 升序（NULL 排最后）→ createTime 升序（FEFO + FIFO 退化）
2. 依次取批次分配：allocate = min(可用量, 剩余需求)；可用量 = qty - lockedQty
3. 全部满足 → 返回分配明细列表 [{batchNo, locationId, expiryDate, qty}, ...]
4. 有缺口 → 抛 BizException（调用方事务回滚）
```

**关键设计：分配计划器是纯函数**（不触碰数据库），排序与拆分规则可独立单元测试；OutboundService 负责加锁、落库、写流水。

### 2.4 跨批次分配明细（测试后修订）

一次拣货可能跨多个批次。明细表新增 `alloc_detail` 字段保存完整分配 JSON：

```json
[{"batchNo":"B2026-01","locationId":3,"expiryDate":"2026-01-10","qty":30},
 {"batchNo":"B2026-02","locationId":3,"expiryDate":"2026-02-10","qty":20}]
```

- `batchNo/locationId/expiryDate` 保留**主批次**（首个分配批次，兼容展示）；
- 发货时解析 `alloc_detail` **逐批次扣减**；旧数据（无 JSON）退化为单批次扣减，向后兼容。

> 该设计来自测试阶段发现的缺陷（见 test.md 缺陷 D1）：初版跨批次分配时明细仅记录最后一个批次，发货会扣错批次。

### 2.5 并发安全

| 措施 | 说明 |
| --- | --- |
| Redis 分布式锁 | Key=`outbound:sku:{skuId}`，等待 10s / 持有 5s；SETNX + Lua 校验 token 释放，防误删 |
| 锁范围 | 查询批次 → FefoPlanner 分配 → 更新 lockedQty（拣货）；查询 → 逐批次扣减（发货） |
| 乐观锁兜底 | MyBatis-Plus updateById 单字段更新；预留 version 字段扩展 |
| 数量校验 | 拣货数量 > 0、不得超过应拣数量、库存缺口抛异常回滚 |

## 三、接口设计

| 接口 | 方法 | 说明 |
| --- | --- | --- |
| `/outbound/create` | POST | 创建出库单（单号 OB+时间戳+随机码，明细可多 SKU），初始 WAIT_PICK |
| `/outbound/{id}/pick` | POST | 扫码拣货：参数 outboundId、skuId、qty；加锁→FEFO 分配→锁定→流转状态 |
| `/outbound/{id}/ship` | POST | 复核发货：按 alloc_detail 逐批次扣减，写 OUT 流水，状态 → SHIPPED |

## 四、数据模型（核心字段）

| 表 | 关键字段 | 说明 |
| --- | --- | --- |
| inventory | sku_id, batch_no, expiry_date, location_id, qty, locked_qty | SKU+批次+库位 三维粒度 |
| outbound_order | outbound_no, status | 状态机 |
| outbound_order_item | qty(应拣), picked_qty(已拣), batch_no(主批次), **alloc_detail(分配 JSON)** | 跨批次明细 |
| inventory_log | sku_id, batch_no, op_type(LOCK/OUT/IN), qty, biz_no | 全程留痕 |

## 五、类职责划分

| 类 | 职责 |
| --- | --- |
| `FefoPlanner` | 纯逻辑：排序 + 分配 + 缺口校验，无副作用，可单测 |
| `OutboundService` | 编排：状态机校验 → 加锁 → 调 Planner → 落库/写流水 → 解锁 |
| `DistributedLockUtil` | SETNX 加锁 / Lua 释放，token 防误删 |
| `OutboundController` | 接口层，参数校验 |

## 六、风险与对策

| 风险 | 对策 |
| --- | --- |
| 锁超时导致临界区未完成 | 持有期 5s 远大于临界区耗时；超时未释放由 Lua token 保护不误删 |
| 一次拣货跨多批次发货扣错 | alloc_detail 完整明细（V1.1 修订，缺陷 D1 修复） |
| 库存不足 | Planner 抛异常，事务回滚，锁定与流水一并撤销 |
| 旧数据兼容 | ship 解析失败/为空时退化为单批次扣减 |
