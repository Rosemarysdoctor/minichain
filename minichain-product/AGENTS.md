# AGENTS.md — minichain-product（商品服务）

> 面向 AI 代理的模块规约。

## 定位

商品服务（8102）：类目树、SKU（批次/效期/一品多码），按组织隔离。

## 目录与职责

| 目录/类 | 职责 |
| --- | --- |
| `controller/CategoryController.java` | 类目树 |
| `controller/SkuController.java` | SKU 增删改查（按 orgId 隔离） |
| `service/SkuService.java` | SKU 业务 |
| entity/mapper | Category、Sku、SkuAttribute、SkuBarcode、SupplierSku |

## 关键约定

1. **SKU 按组织隔离**：查询走 `TenantContext.getOrgId(authorization)`，SQL 拼 `org_id = ?`；`sku_code` 是 `(org_id, sku_code)` 联合唯一。
2. **orgId 语义**：null = 平台共享/超管看全部；非 null = 仅本组织。
3. **SKU 属性**：批次管理、效期管理、一品多码（`SkuBarcode`）、供应商 SKU 映射（`SupplierSku`）。
4. **统一返回**：`Result<T>`，分页 `PageResult<T>`。

## 改动须知

- 新增 SKU 字段需同步更新实体 + 数据库迁移脚本；
- SKU 是库存/采购的下游依赖，改动 SKU 编码规则会影响其他模块。
