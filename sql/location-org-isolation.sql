-- ============================================================
-- MiniChain / 云链 —— 库位表补 org_id 租户隔离迁移脚本（V1.0，幂等版）
-- 目标：补齐 warehouse_location 缺失的 org_id，修复「库位推荐跨组织越权」问题
-- 背景：multi-tenant-migration.sql 曾给 inventory/inventory_log/purchase_order/sku
--       补了 org_id，但遗漏了 warehouse_location，导致库位推荐无法按组织隔离。
-- 执行方式：mysql --default-character-set=utf8mb4 -uroot -p < location-org-isolation.sql
-- 说明：幂等设计，可重复执行，不会因 Duplicate column 报错中断。
-- ============================================================

USE minichain;

-- ============================================================
-- 一、warehouse_location 加 org_id 列 + 索引
-- ============================================================

SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='warehouse_location' AND COLUMN_NAME='org_id');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE `warehouse_location` ADD COLUMN `org_id` BIGINT NULL COMMENT ''所属组织ID'' AFTER `warehouse_id`',
    'SELECT ''warehouse_location.org_id 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='warehouse_location' AND INDEX_NAME='idx_org');
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE `warehouse_location` ADD KEY idx_org (org_id)',
    'SELECT ''warehouse_location.idx_org 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ============================================================
-- 二、历史数据回填：从所属仓库反查 org_id
-- ============================================================

UPDATE `warehouse_location` wl
LEFT JOIN `warehouse` w ON w.id = wl.warehouse_id
SET wl.org_id = w.org_id
WHERE wl.org_id IS NULL AND w.id IS NOT NULL;

-- 兜底：仍无 org_id 的（未挂靠仓库）归入平台默认组织 org_id=1
UPDATE `warehouse_location` SET org_id = 1 WHERE org_id IS NULL;

-- ============================================================
-- 完成
-- ============================================================
SELECT '库位表 org_id 租户隔离迁移完成（幂等，可重复执行）' AS result;
