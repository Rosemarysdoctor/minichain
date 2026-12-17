-- ============================================================
-- MiniChain / 云链 —— 库存预警表补 org_id 租户隔离迁移脚本（V1.0，幂等版）
-- 背景：alert_record 表缺 org_id，导致预警扫描/查询无法按组织隔离。
-- 回填：通过 sku_id 反查组织归属；无归属的归入平台默认组织 org_id=1。
-- 执行方式：mysql --default-character-set=utf8mb4 -uroot -p < alert-org-isolation.sql
-- ============================================================

USE minichain;

SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='alert_record' AND COLUMN_NAME='org_id');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE `alert_record` ADD COLUMN `org_id` BIGINT NULL COMMENT ''所属组织ID'' AFTER `id`',
    'SELECT ''alert_record.org_id 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='alert_record' AND INDEX_NAME='idx_org');
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE `alert_record` ADD KEY idx_org (org_id)',
    'SELECT ''alert_record.idx_org 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 回填：从 sku 反查 org_id
UPDATE `alert_record` ar
LEFT JOIN `sku` s ON s.id = ar.sku_id
SET ar.org_id = s.org_id
WHERE ar.org_id IS NULL AND s.org_id IS NOT NULL;

-- 兜底：仍无 org 的归入平台默认组织
UPDATE `alert_record` SET org_id = 1 WHERE org_id IS NULL;

SELECT '库存预警表 org_id 租户隔离迁移完成（幂等，可重复执行）' AS result;
