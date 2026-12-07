-- =====================================================
-- 供应商多租户改造：supplier 主数据 + 老板↔供应商多对多关系
-- =====================================================

-- 1. 供应商主数据表
CREATE TABLE IF NOT EXISTS supplier (
    id            BIGINT       NOT NULL COMMENT '雪花 ID',
    supplier_name VARCHAR(128) NOT NULL COMMENT '供应商名称',
    contact       VARCHAR(64)  NULL COMMENT '联系人',
    phone         VARCHAR(32)  NULL COMMENT '联系电话',
    address       VARCHAR(255) NULL COMMENT '地址',
    status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1-正常 0-停用',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_supplier_name (supplier_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '供应商主数据';

-- 2. 老板(组织) ↔ 供应商 多对多关系表
CREATE TABLE IF NOT EXISTS org_supplier (
    id          BIGINT   NOT NULL COMMENT '雪花 ID',
    org_id      BIGINT   NOT NULL COMMENT '组织(老板) ID',
    supplier_id BIGINT   NOT NULL COMMENT '供应商 ID',
    status      TINYINT  NOT NULL DEFAULT 1 COMMENT '1-合作中 0-已解除',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_org_supplier (org_id, supplier_id),
    KEY idx_supplier_org (supplier_id, org_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '组织-供应商 供货关系(多对多)';

-- 3. sys_user 加 user_type 和 supplier_id
ALTER TABLE sys_user
    ADD COLUMN user_type   VARCHAR(16) NULL COMMENT 'ADMIN/OWNER/STAFF/SUPPLIER' AFTER nickname,
    ADD COLUMN supplier_id BIGINT      NULL COMMENT '供应商 ID(供应商账号时非空)' AFTER org_id;

-- 4. 回填已有用户类型：admin -> ADMIN，老板 -> OWNER
UPDATE sys_user SET user_type = 'ADMIN'  WHERE username = 'admin' AND user_type IS NULL;
UPDATE sys_user SET user_type = 'OWNER'  WHERE org_id IS NOT NULL AND user_type IS NULL;
