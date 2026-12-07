-- ============================================================
-- MiniChain / 云链 —— 多租户（组织/仓库）数据隔离 迁移脚本
-- 目标：不同老板(org) 拥有各自仓库，员工只能看到本组织的货
-- 层级：org(组织/租户) -> warehouse(仓库) -> warehouse_location(库位) -> inventory(库存)
-- ============================================================

USE minichain;

-- ============================================================
-- 一、组织表（租户）：一个老板 = 一个 org
-- ============================================================
CREATE TABLE IF NOT EXISTS `org` (
    id          BIGINT       NOT NULL COMMENT '组织ID(雪花)',
    org_name    VARCHAR(128) NOT NULL COMMENT '组织/公司名称',
    contact     VARCHAR(64)  NULL COMMENT '联系人',
    phone       VARCHAR(32)  NULL COMMENT '联系电话',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1-正常 0-停用',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
) COMMENT '组织(租户)';

-- ============================================================
-- 二、仓库表：一个组织下可有多个仓库
-- ============================================================
CREATE TABLE IF NOT EXISTS `warehouse` (
    id          BIGINT       NOT NULL COMMENT '仓库ID(雪花)',
    org_id      BIGINT       NOT NULL COMMENT '所属组织ID',
    wh_name     VARCHAR(128) NOT NULL COMMENT '仓库名称',
    wh_code     VARCHAR(64)  NOT NULL COMMENT '仓库编码',
    address     VARCHAR(256) NULL COMMENT '仓库地址',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1-启用 0-停用',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_org (org_id),
    UNIQUE KEY uk_org_code (org_id, wh_code)
) COMMENT '仓库';

-- ============================================================
-- 三、库位表加 warehouse_id 字段
-- ============================================================
ALTER TABLE `warehouse_location`
    ADD COLUMN `warehouse_id` BIGINT NULL COMMENT '所属仓库ID' AFTER `id`,
    ADD KEY idx_warehouse (warehouse_id);

-- ============================================================
-- 四、SKU 加 org_id 字段（商品目录按组织隔离）
-- ============================================================
ALTER TABLE `sku`
    ADD COLUMN `org_id` BIGINT NULL COMMENT '所属组织ID(空=平台共享)' AFTER `id`,
    ADD KEY idx_org (org_id);

-- sku_code 原为全局唯一，改为 (org_id, sku_code) 联合唯一
ALTER TABLE `sku` DROP INDEX `uk_sku_code`;
ALTER TABLE `sku` ADD UNIQUE KEY uk_org_sku_code (org_id, sku_code);

-- ============================================================
-- 五、库存 / 流水 / 采购单 加 org_id（冗余，加速隔离查询）
-- ============================================================
ALTER TABLE `inventory`
    ADD COLUMN `org_id` BIGINT NULL COMMENT '所属组织ID' AFTER `id`,
    ADD KEY idx_org (org_id);

ALTER TABLE `inventory_log`
    ADD COLUMN `org_id` BIGINT NULL COMMENT '所属组织ID' AFTER `id`,
    ADD KEY idx_org (org_id);

ALTER TABLE `purchase_order`
    ADD COLUMN `org_id` BIGINT NULL COMMENT '所属组织ID' AFTER `id`,
    ADD KEY idx_org (org_id);

-- ============================================================
-- 六、数据迁移：现有数据归入「平台默认组织」
--    默认组织 org_id=1，默认仓库 warehouse_id=1
-- ============================================================
INSERT INTO `org` (id, org_name, contact, status)
VALUES (1, '平台默认组织', 'admin', 1)
ON DUPLICATE KEY UPDATE org_name = org_name;

INSERT INTO `warehouse` (id, org_id, wh_name, wh_code, status)
VALUES (1, 1, '默认仓库', 'WH-DEFAULT', 1)
ON DUPLICATE KEY UPDATE wh_name = wh_name;

-- 现有库位归到默认仓库
UPDATE `warehouse_location` SET warehouse_id = 1 WHERE warehouse_id IS NULL;

-- 现有 SKU 归到默认组织
UPDATE `sku` SET org_id = 1 WHERE org_id IS NULL;

-- 现有库存/流水/采购单归到默认组织（通过 sku/location 反查归属）
UPDATE `inventory` i SET i.org_id = 1 WHERE i.org_id IS NULL;
UPDATE `inventory_log` l SET l.org_id = 1 WHERE l.org_id IS NULL;
UPDATE `purchase_order` p SET p.org_id = 1 WHERE p.org_id IS NULL;

-- ============================================================
-- 完成
-- ============================================================
