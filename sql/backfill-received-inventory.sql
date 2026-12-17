-- ============================================================
-- MiniChain / 云链 —— 历史已收货数据补录库存脚本（幂等）
-- 背景：修复前「商户确认收货」只改采购单状态、不写 inventory 库存表，
--       导致 org=2133027850557001730 已 COMPLETED 的两张采购单的货
--       （共 12 件薯片）在库存/流水/大屏/仓库中查不到。
-- 本脚本把这两单的到货数量补录进 inventory + inventory_log。
-- 执行方式：mysql --default-character-set=utf8mb4 -uroot -p < backfill-received-inventory.sql
-- ============================================================

USE minichain;

SET @org := 2133027850557001730;
SET @sku := 2133028137891962882;
SET @loc := 2133033365877972994;  -- 该组织默认库位 A-01-03-06

-- 1) 补录库存：若已存在则累加，否则插入
SET @inv_id := (SELECT id FROM inventory WHERE org_id = @org AND sku_id = @sku AND (location_id <=> @loc) LIMIT 1);

SET @sql := IF(@inv_id IS NULL,
    'INSERT INTO inventory(id, org_id, sku_id, batch_no, location_id, qty, locked_qty, min_qty, create_time, update_time) VALUES(2133550000000000001, @org, @sku, NULL, @loc, 12, 0, 0, NOW(), NOW())',
    'UPDATE inventory SET qty = qty + 12, update_time = NOW() WHERE id = @inv_id');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2) 补录流水（对应两个已收货入库单）
INSERT INTO inventory_log(id, org_id, sku_id, batch_no, location_id, op_type, qty, biz_no, remark, create_time)
SELECT 2133550000000000002, @org, @sku, NULL, @loc, 'IN', 6, 'IN20261216105112323', '历史收货补录', NOW()
WHERE NOT EXISTS (SELECT 1 FROM inventory_log WHERE biz_no = 'IN20261216105112323' AND op_type = 'IN');

INSERT INTO inventory_log(id, org_id, sku_id, batch_no, location_id, op_type, qty, biz_no, remark, create_time)
SELECT 2133550000000000003, @org, @sku, NULL, @loc, 'IN', 6, 'IN20261216110405128', '历史收货补录', NOW()
WHERE NOT EXISTS (SELECT 1 FROM inventory_log WHERE biz_no = 'IN20261216110405128' AND op_type = 'IN');

SELECT '历史已收货库存补录完成' AS result;
