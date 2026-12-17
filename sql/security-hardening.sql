-- ============================================================
-- MiniChain / 云链 —— 安全加固迁移脚本（V1.4，幂等版）
-- 目标：补齐租户隔离缺口 + 采购单职责分离字段
-- 对应安全审计报告：修复 #4/#6/#7/#9（数据库层面）
-- 执行方式：mysql --default-character-set=utf8mb4 -uroot -p < security-hardening.sql
--
-- 说明：本脚本为幂等设计，可重复执行。每个 ALTER 前先检查列/索引是否存在，
--       已存在则跳过，不会因 Duplicate column 报错中断。
-- ============================================================

USE minichain;

-- ============================================================
-- 一、出入库/报损/盘点单 加 org_id
-- ============================================================

-- outbound_order.org_id
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='outbound_order' AND COLUMN_NAME='org_id');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE `outbound_order` ADD COLUMN `org_id` BIGINT NULL COMMENT ''所属组织ID'' AFTER `id`',
    'SELECT ''outbound_order.org_id 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='outbound_order' AND INDEX_NAME='idx_org');
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE `outbound_order` ADD KEY idx_org (org_id)',
    'SELECT ''outbound_order.idx_org 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- inbound_receipt.org_id
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='inbound_receipt' AND COLUMN_NAME='org_id');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE `inbound_receipt` ADD COLUMN `org_id` BIGINT NULL COMMENT ''所属组织ID'' AFTER `id`',
    'SELECT ''inbound_receipt.org_id 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='inbound_receipt' AND INDEX_NAME='idx_org');
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE `inbound_receipt` ADD KEY idx_org (org_id)',
    'SELECT ''inbound_receipt.idx_org 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- loss_report.org_id
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='loss_report' AND COLUMN_NAME='org_id');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE `loss_report` ADD COLUMN `org_id` BIGINT NULL COMMENT ''所属组织ID'' AFTER `id`',
    'SELECT ''loss_report.org_id 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='loss_report' AND INDEX_NAME='idx_org');
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE `loss_report` ADD KEY idx_org (org_id)',
    'SELECT ''loss_report.idx_org 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- stocktake_order.org_id
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='stocktake_order' AND COLUMN_NAME='org_id');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE `stocktake_order` ADD COLUMN `org_id` BIGINT NULL COMMENT ''所属组织ID'' AFTER `id`',
    'SELECT ''stocktake_order.org_id 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='stocktake_order' AND INDEX_NAME='idx_org');
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE `stocktake_order` ADD KEY idx_org (org_id)',
    'SELECT ''stocktake_order.idx_org 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ============================================================
-- 二、采购单加职责分离字段：提交人 / 审批人
-- ============================================================

SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='purchase_order' AND COLUMN_NAME='creator_id');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE `purchase_order` ADD COLUMN `creator_id` BIGINT NULL COMMENT ''提交人(用户ID)'' AFTER `supplier_id`',
    'SELECT ''purchase_order.creator_id 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA='minichain' AND TABLE_NAME='purchase_order' AND COLUMN_NAME='approver_id');
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE `purchase_order` ADD COLUMN `approver_id` BIGINT NULL COMMENT ''审批人(用户ID)'' AFTER `creator_id`',
    'SELECT ''purchase_order.approver_id 已存在，跳过''');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ============================================================
-- 三、历史数据回填：归入平台默认组织 org_id=1
-- ============================================================
UPDATE `outbound_order` SET org_id = 1 WHERE org_id IS NULL;
UPDATE `inbound_receipt` SET org_id = 1 WHERE org_id IS NULL;
UPDATE `loss_report`    SET org_id = 1 WHERE org_id IS NULL;
UPDATE `stocktake_order` SET org_id = 1 WHERE org_id IS NULL;

-- ============================================================
-- 完成
-- ============================================================
SELECT '安全加固迁移脚本执行完成（幂等，可重复执行）' AS result;
