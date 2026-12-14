-- ============================================================
-- MiniChain / 云链 —— 安全加固迁移脚本（V1.3）
-- 目标：补齐租户隔离缺口 + 采购单职责分离字段
-- 对应安全审计报告：修复 #4/#6/#7/#9（数据库层面）
-- 执行方式：mysql --default-character-set=utf8mb4 -uroot -p < security-hardening.sql
-- ============================================================

USE minichain;

-- ============================================================
-- 一、出入库/报损/盘点单 加 org_id（此前仅 inventory/inventory_log/purchase_order 有）
-- ============================================================
ALTER TABLE `outbound_order`
    ADD COLUMN `org_id` BIGINT NULL COMMENT '所属组织ID' AFTER `id`,
    ADD KEY idx_org (org_id);

ALTER TABLE `inbound_receipt`
    ADD COLUMN `org_id` BIGINT NULL COMMENT '所属组织ID' AFTER `id`,
    ADD KEY idx_org (org_id);

ALTER TABLE `loss_report`
    ADD COLUMN `org_id` BIGINT NULL COMMENT '所属组织ID' AFTER `id`,
    ADD KEY idx_org (org_id);

ALTER TABLE `stocktake_order`
    ADD COLUMN `org_id` BIGINT NULL COMMENT '所属组织ID' AFTER `id`,
    ADD KEY idx_org (org_id);

-- ============================================================
-- 二、采购单加职责分离字段：提交人 / 审批人
-- ============================================================
ALTER TABLE `purchase_order`
    ADD COLUMN `creator_id`  BIGINT NULL COMMENT '提交人(用户ID)' AFTER `supplier_id`,
    ADD COLUMN `approver_id` BIGINT NULL COMMENT '审批人(用户ID)' AFTER `creator_id`;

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
