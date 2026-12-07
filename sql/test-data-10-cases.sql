-- ============================================================
-- MiniChain 测试用例数据（10 个完整业务场景）
-- 覆盖：商品SKU + 库存 + 库位 + 采购单 + 出库单 + 库存预警
-- 用于让系统各页面有完整数据可演示
-- 注意：ID 使用手动指定的雪花风格大整数，避免与现有数据冲突
-- ============================================================

SET NAMES utf8mb4;

-- ============================================================
-- 用例1：零食类新增SKU「乐事薯片原味」，低库存触发预警
-- ============================================================
INSERT INTO sku (id, sku_code, barcode, name, category_id, unit, spec, brand, batch_required, shelf_life_days, status)
VALUES (1004, 'SKU-1004', '6901001100104', '乐事薯片原味', 110, '袋', '70g*24', '乐事', 1, 180, 1);

INSERT INTO inventory (id, sku_id, batch_no, expiry_date, location_id, qty, locked_qty, min_qty)
VALUES (10001, 1004, 'B20260301', '2027-03-01', 2, 30, 0, 100);   -- 存量30 < 阈值100 → 低库存

INSERT INTO alert_record (id, alert_type, sku_id, batch_no, location_id, message, handled)
VALUES (20001, 'LOW_STOCK', 1004, 'B20260301', 2, '低库存预警: 现存 30 低于阈值 100', 0);

-- ============================================================
-- 用例2：饮料类新增SKU「可口可乐罐装」，临期批次触发预警
-- ============================================================
INSERT INTO sku (id, sku_code, barcode, name, category_id, unit, spec, brand, batch_required, shelf_life_days, status)
VALUES (1005, 'SKU-1005', '6901001100105', '可口可乐罐装', 111, '箱', '330ml*24', '可口可乐', 1, 365, 1);

INSERT INTO inventory (id, sku_id, batch_no, expiry_date, location_id, qty, locked_qty, min_qty)
VALUES (10002, 1005, 'B20251201', '2026-12-15', 3, 120, 0, 50);   -- 效期临近 → 临期预警

INSERT INTO alert_record (id, alert_type, sku_id, batch_no, location_id, message, handled)
VALUES (20002, 'EXPIRING', 1005, 'B20251201', 3, '临期预警: 效期 2026-12-15，距今不足 30 天', 0);

-- ============================================================
-- 用例3：文具类新增SKU「晨光中性笔」，正常库存无预警
-- ============================================================
INSERT INTO sku (id, sku_code, barcode, name, category_id, unit, spec, brand, batch_required, shelf_life_days, status)
VALUES (1006, 'SKU-1006', '6901001100106', '晨光中性笔 0.5mm', 102, '支', '0.5mm*12', '晨光', 0, NULL, 1);

INSERT INTO inventory (id, sku_id, batch_no, expiry_date, location_id, qty, locked_qty, min_qty)
VALUES (10003, 1006, NULL, NULL, 4, 500, 0, 50);   -- 正常库存

-- ============================================================
-- 用例4：采购单（待审批）—— 补货「乐事薯片」
-- ============================================================
INSERT INTO purchase_order (id, order_no, supplier_id, status, total_amount, remark)
VALUES (30001, 'PO-20261202-0001', 9001, 'PENDING_APPROVAL', 4200.00, '零食补货-乐事薯片');

INSERT INTO purchase_order_item (id, order_id, sku_id, qty, price, arrived_qty)
VALUES (30011, 30001, 1004, 100, 42.00, 0);

-- ============================================================
-- 用例5：采购单（已下单）—— 采购「可口可乐」
-- ============================================================
INSERT INTO purchase_order (id, order_no, supplier_id, status, total_amount, remark)
VALUES (30002, 'PO-20261202-0002', 9002, 'ORDERED', 7200.00, '饮料补货-可口可乐');

INSERT INTO purchase_order_item (id, order_id, sku_id, qty, price, arrived_qty)
VALUES (30012, 30002, 1005, 200, 36.00, 0);

-- ============================================================
-- 用例6：采购单（已完成）—— 历史采购「晨光中性笔」
-- ============================================================
INSERT INTO purchase_order (id, order_no, supplier_id, status, total_amount, remark)
VALUES (30003, 'PO-20261201-0003', 9003, 'COMPLETED', 1500.00, '文具采购-晨光中性笔');

INSERT INTO purchase_order_item (id, order_id, sku_id, qty, price, arrived_qty)
VALUES (30013, 30003, 1006, 500, 3.00, 500);

-- ============================================================
-- 用例7：出库单（待拣货）—— 客户订单出库「闲趣饼干」
-- ============================================================
INSERT INTO outbound_order (id, outbound_no, status, customer_name, remark)
VALUES (40001, 'OB-20261202-0001', 'WAIT_PICK', '张记便利店', '零售补货-闲趣饼干');

INSERT INTO outbound_order_item (id, order_id, sku_id, qty, picked_qty, batch_no, location_id, expiry_date)
VALUES (40011, 40001, 1001, 50, 0, 'B20260101', 1, '2027-05-01');

-- ============================================================
-- 用例8：出库单（拣货中）—— 出库「冰露矿泉水」
-- ============================================================
INSERT INTO outbound_order (id, outbound_no, status, customer_name, remark)
VALUES (40002, 'OB-20261202-0002', 'PICKING', '李记超市', '零售补货-冰露矿泉水');

INSERT INTO outbound_order_item (id, order_id, sku_id, qty, picked_qty, batch_no, location_id, expiry_date)
VALUES (40012, 40002, 1002, 100, 60, 'B20260201', 3, '2027-11-01');

-- ============================================================
-- 用例9：出库单（已发货）—— 历史出库「纳米记事本」
-- ============================================================
INSERT INTO outbound_order (id, outbound_no, status, customer_name, remark)
VALUES (40003, 'OB-20261201-0003', 'SHIPPED', '文轩文具店', '文具出货-纳米记事本');

INSERT INTO outbound_order_item (id, order_id, sku_id, qty, picked_qty, batch_no, location_id, expiry_date)
VALUES (40013, 40003, 1003, 100, 100, NULL, 4, NULL);

-- ============================================================
-- 用例10：库存流水 + 供应商SKU关联（历史出入库记录，支撑报表/呆滞分析）
-- ============================================================
-- 供应商SKU关联
INSERT INTO supplier_sku (id, supplier_id, sku_id, supply_price)
VALUES (50001, 9001, 1004, 38.00),
       (50002, 9002, 1005, 32.00),
       (50003, 9003, 1006, 2.50);

-- 库存流水（入库记录）
INSERT INTO inventory_log (id, sku_id, batch_no, location_id, op_type, qty, biz_no)
VALUES (60001, 1004, 'B20260301', 2, 'IN', 100, 'PO-20261202-0001'),
       (60002, 1005, 'B20251201', 3, 'IN', 200, 'PO-20261202-0002'),
       (60003, 1006, NULL, 4, 'IN', 500, 'PO-20261201-0003');

-- 库存流水（出库记录，支撑呆滞分析）
INSERT INTO inventory_log (id, sku_id, batch_no, location_id, op_type, qty, biz_no)
VALUES (60004, 1003, NULL, 4, 'OUT', 100, 'OB-20261201-0003');
