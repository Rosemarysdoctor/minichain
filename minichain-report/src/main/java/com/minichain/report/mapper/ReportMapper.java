package com.minichain.report.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 报表聚合查询 Mapper（注解 SQL）
 * <p>
 * 注意：跨服务直查业务表是骨架简化实现，正式环境应通过数据同步/聚合表
 * （如 Canal -> 数仓，或各服务提供统计接口）获取数据。
 */
public interface ReportMapper {

    /** SKU 总数 */
    @Select("SELECT COUNT(*) FROM sku")
    long countSku();

    /** 库存总量（件） */
    @Select("SELECT IFNULL(SUM(qty), 0) FROM inventory")
    long sumStockQty();

    /** 未处理预警数 */
    @Select("SELECT COUNT(*) FROM alert_record WHERE handled = 1")
    long countAlerts();

    /** 今日入库量 */
    @Select("SELECT IFNULL(SUM(qty), 0) FROM inventory_log " +
            "WHERE op_type = 'IN' AND DATE(create_time) = CURDATE()")
    long sumTodayInbound();

    /** 今日出库量 */
    @Select("SELECT IFNULL(SUM(qty), 0) FROM inventory_log " +
            "WHERE op_type = 'OUT' AND DATE(create_time) = CURDATE()")
    long sumTodayOutbound();

    /** 近 N 天入库趋势：日期 + 数量（适配 ECharts 折线图） */
    @Select("SELECT DATE_FORMAT(create_time, '%Y-%m-%d') AS date, IFNULL(SUM(qty), 0) AS qty " +
            "FROM inventory_log " +
            "WHERE op_type = 'IN' AND create_time >= DATE_SUB(CURDATE(), INTERVAL #{days} DAY) " +
            "GROUP BY date ORDER BY date")
    List<Map<String, Object>> inboundTrend(int days);

    /** 近 N 天出库趋势 */
    @Select("SELECT DATE_FORMAT(create_time, '%Y-%m-%d') AS date, IFNULL(SUM(qty), 0) AS qty " +
            "FROM inventory_log " +
            "WHERE op_type = 'OUT' AND create_time >= DATE_SUB(CURDATE(), INTERVAL #{days} DAY) " +
            "GROUP BY date ORDER BY date")
    List<Map<String, Object>> outboundTrend(int days);

    /**
     * 库存周转率（简化公式：当日出库数量 / 平均库存）。
     * 简化说明：分母用当前库存总量近似"平均库存"；
     * 正式实现应基于每日库存快照表计算 (期初+期末)/2，并走数仓聚合。
     */
    @Select("""
            SELECT DATE_FORMAT(l.create_time, '%Y-%m-%d') AS date,
                   SUM(l.qty) AS outQty,
                   ROUND(SUM(l.qty) / GREATEST(
                       (SELECT IFNULL(SUM(i.qty), 0) FROM inventory i), 1), 4) AS turnover
            FROM inventory_log l
            WHERE l.op_type = 'OUT'
              AND l.create_time >= DATE_SUB(CURDATE(), INTERVAL #{days} DAY)
            GROUP BY date
            ORDER BY date
            """)
    List<Map<String, Object>> turnover(int days);

    /**
     * 供货统计：按 SKU 聚合采购数量与金额（含时间范围 + 供应商隔离）
     */
    @Select("<script>" +
            "SELECT s.name AS skuName, s.sku_code AS skuCode, " +
            "IFNULL(SUM(i.qty), 0) AS quantity, " +
            "IFNULL(SUM(i.qty * i.price), 0) AS amount " +
            "FROM purchase_order_item i " +
            "JOIN sku s ON s.id = i.sku_id " +
            "JOIN purchase_order o ON o.id = i.order_id " +
            "<where>" +
            "<if test='supplierId != null'> AND o.supplier_id = #{supplierId}</if>" +
            "<if test='beginDate != null and beginDate != \"\"'> AND DATE(o.create_time) &gt;= #{beginDate}</if>" +
            "<if test='endDate != null and endDate != \"\"'> AND DATE(o.create_time) &lt;= #{endDate}</if>" +
            "</where>" +
            "GROUP BY s.id, s.name, s.sku_code " +
            "ORDER BY quantity DESC" +
            "</script>")
    List<Map<String, Object>> supplyStats(@Param("beginDate") String beginDate,
                                          @Param("endDate") String endDate,
                                          @Param("supplierId") Long supplierId);
}
