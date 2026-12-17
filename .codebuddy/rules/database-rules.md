---
description: 数据库与 SQL 迁移规约。修改数据库/建表/迁移脚本时按需加载。
globs: "sql/**/*.sql"
---

# 数据库与迁移规约

## 脚本清单
- `sql/schema.sql`：基础 26 表 + 初始化数据（admin/admin123 BCrypt）
- `sql/multi-tenant-migration.sql`：多租户（org/warehouse + org_id 字段）
- `sql/supplier-multi-tenant.sql`：供应商多对多（supplier/org_supplier + user_type）
- `sql/security-hardening.sql`：安全加固（单据 org_id + 采购单职责分离字段）
- `sql/location-org-isolation.sql`：库位表补 org_id 租户隔离
- `sql/alert-org-isolation.sql`：库存预警表补 org_id 租户隔离
- `sql/backfill-received-inventory.sql`：历史已收货数据补录库存
- `sql/test-data-10-cases.sql`：10 个业务场景测试数据

## 关键约束
1. 执行 SQL 必须加 `--default-character-set=utf8mb4`，否则中文注释乱码。
2. 新增单据表务必加 `org_id` 字段 + `KEY idx_org`，并在迁移脚本中回填历史数据到默认组织（org_id=1）。
3. `sku_code` 是 `(org_id, sku_code)` 联合唯一，非全局唯一。
4. 密码字段存 BCrypt 哈希，禁止明文。
5. 迁移脚本按执行顺序编号/命名，追加式修改（不覆盖历史脚本）。

## 常见坑
- MyBatis 动态日期参数不能传空串，SQL 里 `DATE(create_time) >= ''` 会报错。
