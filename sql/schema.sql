-- ============================================================
-- MiniChain / 云链 —— 小商品供应链 ERP + WMS 管理平台
-- MySQL 8 建库建表脚本（含索引与初始化数据）
-- ============================================================

CREATE DATABASE IF NOT EXISTS minichain DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE minichain;

-- ============================================================
-- 一、用户体系（RBAC）
-- ============================================================

CREATE TABLE sys_user (
    id          BIGINT       NOT NULL COMMENT '雪花ID',
    username    VARCHAR(64)  NOT NULL COMMENT '登录名',
    password    VARCHAR(128) NOT NULL COMMENT '密码（生产需 BCrypt 加密存储）',
    nickname    VARCHAR(64)  NULL COMMENT '昵称',
    org_id      BIGINT       NULL COMMENT '所属组织ID',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1-启用 0-禁用',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) COMMENT '系统用户';

CREATE TABLE sys_role (
    id          BIGINT      NOT NULL,
    role_name   VARCHAR(64) NOT NULL COMMENT '角色名',
    role_code   VARCHAR(64) NOT NULL COMMENT '角色编码',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_code (role_code)
) COMMENT '系统角色';

CREATE TABLE sys_permission (
    id          BIGINT      NOT NULL,
    perm_name   VARCHAR(64) NOT NULL COMMENT '权限名',
    perm_code   VARCHAR(128) NOT NULL COMMENT '权限编码，如 purchase:approve',
    type        VARCHAR(16) NOT NULL COMMENT 'MENU/BUTTON/API',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_perm_code (perm_code)
) COMMENT '系统权限';

CREATE TABLE sys_user_role (
    id      BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_role (user_id, role_id)
) COMMENT '用户-角色关联';

CREATE TABLE sys_role_permission (
    id            BIGINT NOT NULL,
    role_id       BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_perm (role_id, permission_id)
) COMMENT '角色-权限关联';

-- ============================================================
-- 二、商品
-- ============================================================

CREATE TABLE category (
    id          BIGINT      NOT NULL,
    name        VARCHAR(64) NOT NULL COMMENT '类目名',
    parent_id   BIGINT      NOT NULL DEFAULT 0 COMMENT '父类目ID，0=根',
    level       INT         NOT NULL DEFAULT 1 COMMENT '层级',
    sort        INT         NULL DEFAULT 0,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_parent (parent_id)
) COMMENT '商品类目';

CREATE TABLE sku (
    id               BIGINT       NOT NULL,
    sku_code         VARCHAR(64)  NOT NULL COMMENT 'SKU编码',
    barcode          VARCHAR(64)  NULL COMMENT '主条码',
    name             VARCHAR(128) NOT NULL COMMENT '品名',
    category_id      BIGINT       NULL COMMENT '类目ID',
    unit             VARCHAR(16)  NULL COMMENT '单位',
    spec             VARCHAR(64)  NULL COMMENT '规格',
    brand            VARCHAR(64)  NULL COMMENT '品牌',
    batch_required   TINYINT      NOT NULL DEFAULT 0 COMMENT '是否批次/效期管理 1-是 0-否',
    shelf_life_days  INT          NULL COMMENT '保质期天数（空=无效期管理）',
    status           TINYINT      NOT NULL DEFAULT 1 COMMENT '1-上架 0-下架',
    create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sku_code (sku_code),
    KEY idx_barcode (barcode),
    KEY idx_category (category_id)
) COMMENT 'SKU';

CREATE TABLE sku_barcode (
    id          BIGINT      NOT NULL,
    sku_id      BIGINT      NOT NULL,
    barcode     VARCHAR(64) NOT NULL COMMENT '条码（一品多码）',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_barcode (barcode),
    KEY idx_sku (sku_id)
) COMMENT 'SKU 副条码（一品多码）';

CREATE TABLE sku_attribute (
    id          BIGINT      NOT NULL,
    sku_id      BIGINT      NOT NULL,
    attr_name   VARCHAR(64) NOT NULL,
    attr_value  VARCHAR(256) NULL,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_sku (sku_id)
) COMMENT 'SKU 扩展属性';

CREATE TABLE supplier_sku (
    id           BIGINT        NOT NULL,
    supplier_id  BIGINT        NOT NULL COMMENT '供应商ID（骨架预留）',
    sku_id       BIGINT        NOT NULL,
    supply_price DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '供货价',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_supplier_sku (supplier_id, sku_id)
) COMMENT '供应商-SKU 供货价';

-- ============================================================
-- 三、采购
-- ============================================================

CREATE TABLE purchase_order (
    id           BIGINT        NOT NULL,
    order_no     VARCHAR(64)   NOT NULL COMMENT '采购单号',
    supplier_id  BIGINT        NOT NULL,
    status       VARCHAR(32)   NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PENDING_APPROVAL/APPROVED/ORDERED/PARTIAL_ARRIVED/COMPLETED/CANCELLED',
    companion    VARCHAR(64)   NULL COMMENT '跟单员',
    total_amount DECIMAL(14,2) NOT NULL DEFAULT 0,
    remark       VARCHAR(512)  NULL,
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_status (status)
) COMMENT '采购单';

CREATE TABLE purchase_order_item (
    id          BIGINT        NOT NULL,
    order_id    BIGINT        NOT NULL,
    sku_id      BIGINT        NOT NULL,
    qty         INT           NOT NULL COMMENT '采购数量',
    price       DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '单价',
    arrived_qty INT           NOT NULL DEFAULT 0 COMMENT '已到货数量',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_order (order_id)
) COMMENT '采购单明细';

CREATE TABLE inbound_order (
    id               BIGINT      NOT NULL,
    inbound_no       VARCHAR(64) NOT NULL COMMENT '入库单号',
    purchase_order_id BIGINT     NULL COMMENT '关联采购单',
    supplier_id      BIGINT      NULL,
    status           VARCHAR(32) NOT NULL DEFAULT 'WAIT_RECEIVE' COMMENT 'WAIT_RECEIVE/RECEIVING/PUTAWAY/FINISHED',
    remark           VARCHAR(512) NULL,
    create_time      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_inbound_no (inbound_no),
    KEY idx_purchase (purchase_order_id)
) COMMENT '入库单';

CREATE TABLE inbound_order_item (
    id              BIGINT NOT NULL,
    inbound_order_id BIGINT NOT NULL,
    sku_id          BIGINT NOT NULL,
    qty             INT    NOT NULL COMMENT '应入数量',
    received_qty    INT    NOT NULL DEFAULT 0 COMMENT '已收货数量',
    create_time     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_inbound (inbound_order_id)
) COMMENT '入库单明细';

-- ============================================================
-- 四、本地消息表（防丢单核心）
-- ============================================================

CREATE TABLE local_message (
    id          BIGINT      NOT NULL,
    message_id  VARCHAR(64) NOT NULL COMMENT '消息唯一ID（消费幂等键）',
    biz_type    VARCHAR(64) NOT NULL COMMENT 'PURCHASE_CREATED/PURCHASE_ORDERED',
    biz_id      BIGINT      NOT NULL COMMENT '业务单据ID',
    payload     TEXT        NOT NULL COMMENT '消息体 JSON',
    status      VARCHAR(16) NOT NULL DEFAULT 'INIT' COMMENT 'INIT/CONFIRMED/FAILED',
    retry_count INT         NOT NULL DEFAULT 0,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_message_id (message_id),
    KEY idx_status_retry (status, retry_count)
) COMMENT '本地消息表';

-- 消费幂等记录表（消息防重，message_id 唯一索引保证同一消息只处理一次）
CREATE TABLE consume_record (
    id          BIGINT      NOT NULL,
    message_id  VARCHAR(64) NOT NULL COMMENT '消息唯一ID（消费幂等键）',
    status      VARCHAR(16) NOT NULL DEFAULT 'PROCESSING' COMMENT 'PROCESSING/DONE',
    remark      VARCHAR(255) NULL,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_consume_message_id (message_id)
) COMMENT '消费幂等记录表';

-- ============================================================
-- 五、库存 / WMS
-- ============================================================

CREATE TABLE warehouse_location (
    id            BIGINT      NOT NULL,
    location_code VARCHAR(64) NOT NULL COMMENT '库位编码',
    zone          VARCHAR(32) NULL COMMENT '存储区（品类分区）',
    aisle         VARCHAR(16) NULL COMMENT '巷道',
    shelf         VARCHAR(16) NULL COMMENT '货架',
    position      VARCHAR(16) NULL COMMENT '位',
    capacity      INT         NOT NULL DEFAULT 0 COMMENT '容量',
    heat_score    INT         NOT NULL DEFAULT 0 COMMENT '热度分（越高越靠近拣货区）',
    status        TINYINT     NOT NULL DEFAULT 1 COMMENT '1-可用 0-停用',
    create_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_location_code (location_code),
    KEY idx_zone (zone)
) COMMENT '仓库库位';

CREATE TABLE inventory (
    id          BIGINT NOT NULL,
    sku_id      BIGINT NOT NULL,
    batch_no    VARCHAR(64) NULL COMMENT '批次号',
    expiry_date DATE        NULL COMMENT '效期',
    location_id BIGINT      NOT NULL COMMENT '库位ID',
    qty         INT         NOT NULL DEFAULT 0 COMMENT '现存量',
    locked_qty  INT         NOT NULL DEFAULT 0 COMMENT '锁定量',
    min_qty     INT         NOT NULL DEFAULT 0 COMMENT '最低库存阈值',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sku_batch_loc (sku_id, batch_no, location_id),
    KEY idx_expiry (expiry_date)
) COMMENT '库存（SKU+批次+库位三维）';

CREATE TABLE inventory_log (
    id          BIGINT      NOT NULL,
    sku_id      BIGINT      NOT NULL,
    batch_no    VARCHAR(64) NULL,
    location_id BIGINT      NULL,
    op_type     VARCHAR(16) NOT NULL COMMENT 'IN/OUT/LOCK/ADJUST/LOSS',
    qty         INT         NOT NULL,
    biz_no      VARCHAR(64) NULL COMMENT '关联单号',
    remark      VARCHAR(512) NULL,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_sku_batch (sku_id, batch_no),
    KEY idx_op_type_time (op_type, create_time)
) COMMENT '库存流水';

CREATE TABLE inbound_receipt (
    id               BIGINT      NOT NULL,
    receipt_no       VARCHAR(64) NOT NULL COMMENT '收货单号',
    purchase_order_id BIGINT     NULL COMMENT '关联采购入库',
    supplier_id      BIGINT      NULL,
    status           VARCHAR(32) NOT NULL DEFAULT 'WAIT_RECEIVE' COMMENT 'WAIT_RECEIVE/RECEIVING/PUTAWAY/FINISHED',
    remark           VARCHAR(512) NULL,
    create_time      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_receipt_no (receipt_no)
) COMMENT '入库收货单';

CREATE TABLE outbound_order (
    id            BIGINT      NOT NULL,
    outbound_no   VARCHAR(64) NOT NULL COMMENT '出库单号',
    status        VARCHAR(32) NOT NULL DEFAULT 'WAIT_PICK' COMMENT 'WAIT_PICK/PICKING/WAIT_REVIEW/SHIPPED/CANCELLED',
    customer_name VARCHAR(128) NULL COMMENT '收货方',
    remark        VARCHAR(512) NULL,
    create_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_outbound_no (outbound_no),
    KEY idx_status (status)
) COMMENT '出库单';

CREATE TABLE outbound_order_item (
    id          BIGINT NOT NULL,
    order_id    BIGINT NOT NULL,
    sku_id      BIGINT NOT NULL,
    qty         INT    NOT NULL COMMENT '应拣数量',
    picked_qty  INT    NOT NULL DEFAULT 0 COMMENT '已拣数量',
    batch_no    VARCHAR(64) NULL COMMENT 'FEFO 分配批次',
    location_id BIGINT NULL COMMENT '拣货库位',
    expiry_date DATE   NULL COMMENT '批次效期',
    alloc_detail TEXT NULL COMMENT 'FEFO 完整分配明细 JSON（跨批次），发货按此逐批次扣减',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_order (order_id)
) COMMENT '出库单明细';

CREATE TABLE stocktake_order (
    id           BIGINT      NOT NULL,
    stocktake_no VARCHAR(64) NOT NULL COMMENT '盘点单号',
    zone         VARCHAR(32) NULL COMMENT '盘点库区（空=全仓）',
    status       VARCHAR(32) NOT NULL DEFAULT 'WAIT_COUNT' COMMENT 'WAIT_COUNT/COUNTING/WAIT_REVIEW/FINISHED',
    remark       VARCHAR(512) NULL,
    create_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_stocktake_no (stocktake_no)
) COMMENT '盘点单';

CREATE TABLE stocktake_order_item (
    id          BIGINT NOT NULL,
    order_id    BIGINT NOT NULL,
    sku_id      BIGINT NOT NULL,
    batch_no    VARCHAR(64) NULL,
    location_id BIGINT NULL,
    system_qty  INT    NOT NULL COMMENT '账面数量快照',
    actual_qty  INT    NULL COMMENT 'PDA 实盘数量',
    diff_qty    INT    NOT NULL DEFAULT 0 COMMENT '差异 = 实盘 - 账面',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_order (order_id)
) COMMENT '盘点明细';

CREATE TABLE loss_report (
    id          BIGINT      NOT NULL,
    loss_no     VARCHAR(64) NOT NULL COMMENT '报损单号',
    sku_id      BIGINT      NOT NULL,
    batch_no    VARCHAR(64) NULL,
    location_id BIGINT      NULL,
    loss_type   VARCHAR(32) NOT NULL COMMENT 'DAMAGED/EXPIRED/SHORTAGE',
    qty         INT         NOT NULL,
    reason      VARCHAR(512) NULL,
    status      VARCHAR(32) NOT NULL DEFAULT 'PENDING_APPROVAL' COMMENT 'PENDING_APPROVAL/APPROVED/PROCESSED',
    approver    VARCHAR(64) NULL,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_loss_no (loss_no)
) COMMENT '报损单';

CREATE TABLE alert_record (
    id          BIGINT      NOT NULL,
    alert_type  VARCHAR(32) NOT NULL COMMENT 'LOW_STOCK/EXPIRING/STAGNANT',
    sku_id      BIGINT      NOT NULL,
    batch_no    VARCHAR(64) NULL,
    location_id BIGINT      NULL,
    message     VARCHAR(512) NULL COMMENT '预警描述',
    handled     TINYINT     NOT NULL DEFAULT 1 COMMENT '1-未处理 0-已处理',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_type_handled (alert_type, handled),
    KEY idx_sku (sku_id)
) COMMENT '库存预警记录';

-- ============================================================
-- 六、初始化数据
-- ============================================================

-- 管理员账号（密码已 BCrypt 加密，明文为 admin123）
-- 说明：PasswordUtil 使用 BCryptPasswordEncoder 比对，此哈希为 admin123 的 cost=10、$2a$ 前缀哈希
-- 【安全提示】admin123 仅为初始化默认口令，公开展示在脚本与文档中，属弱口令；
--            首次登录后务必立即修改管理员密码（生产/演示环境必须修改），否则任何拿到本仓库的人都能登录。
INSERT INTO sys_user (id, username, password, nickname, status) VALUES
(1, 'admin', '$2a$10$BT2k2XiuUY8n0MPyWgBbceu.pJt51UCQjjQRbQoKhdS4vgrp1.Ml6', '系统管理员', 1);

INSERT INTO sys_role (id, role_name, role_code) VALUES
(1, '超级管理员', 'ADMIN'),
(2, '仓库管理员', 'WAREHOUSE_KEEPER'),
(3, '采购员', 'PURCHASER');

INSERT INTO sys_permission (id, perm_name, perm_code, type) VALUES
(0, '超级管理员通配', '*', 'API'),
(1, '采购审批', 'purchase:approve', 'API'),
(2, '采购下单', 'purchase:place', 'API'),
(3, '报损审批', 'inventory:loss:approve', 'API'),
(4, '盘点复核', 'inventory:stocktake:review', 'API');

-- 超级管理员角色绑定通配权限（hasPermission 中 "*" 直接放行）
INSERT INTO sys_role_permission (id, role_id, permission_id) VALUES
(1, 1, 0),
(2, 2, 3),
(3, 2, 4),
(4, 3, 2);

INSERT INTO sys_user_role (id, user_id, role_id) VALUES (1, 1, 1);

-- 类目示例（两级）
INSERT INTO category (id, name, parent_id, level, sort) VALUES
(100, '食品零食', 0, 1, 1),
(101, '日用百货', 0, 1, 2),
(102, '文具',     0, 1, 3),
(110, '休闲零食', 100, 2, 1),
(111, '饮料',     100, 2, 2);

-- SKU 示例（含批次效期管理 SKU）
INSERT INTO sku (id, sku_code, barcode, name, category_id, unit, spec, brand, batch_required, shelf_life_days, status) VALUES
(1001, 'SKU-1001', '6901001100101', '闲趣饼干 500g',      110, '盒', '500g*12',  '万嘉', 1, 180, 1),
(1002, 'SKU-1002', '6901001100102', '冰露矿泉水 550ml',   111, '箱', '550ml*24', '冰露', 1, 365, 1),
(1003, 'SKU-1003', '6901001100103', '纳米记事本 A5',      102, '本', 'A5/40页',  '文兴', 0, NULL, 1);

-- 一品多码示例
INSERT INTO sku_barcode (id, sku_id, barcode) VALUES (1, 1001, '6901001100101'), (2, 1001, '6901009999999');

-- 库位示例（按品类分区）
INSERT INTO warehouse_location (id, location_code, zone, aisle, shelf, position, capacity, heat_score, status) VALUES
(1, 'A-01-01-01', 'SNACK',      'A01', '01', '01', 500, 90, 1),
(2, 'A-01-01-02', 'SNACK',      'A01', '01', '02', 500, 80, 1),
(3, 'B-02-01-01', 'BEVERAGE',   'B02', '01', '01', 1000, 95, 1),
(4, 'C-03-01-01', 'STATIONERY', 'C03', '01', '01', 800, 60, 1);

-- 库存示例
INSERT INTO inventory (id, sku_id, batch_no, expiry_date, location_id, qty, locked_qty, min_qty) VALUES
(1, 1001, 'B20260101', '2027-05-01', 1, 200, 0, 50),
(2, 1002, 'B20260201', '2027-11-01', 3, 800, 0, 100),
(3, 1003, NULL,        NULL,         4, 300, 0, 80);
