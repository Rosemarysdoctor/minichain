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
 * <p>
 * 多租户隔离：所有大屏统计按当前组织 orgId 过滤；orgId 为 null 表示平台超管看全部。
 * alert_record 表无 org_id，通过 join sku 反查组织归属。
 */
public interface ReportMapper {

    /** SKU 总数（按组织隔离） */
    @Select("<script>" +
            "SELECT COUNT(*) FROM sku " +
            "<where>" +
            "<if test='orgId != null'> org_id = #{orgId}</if>" +
            "</where>" +
            "</script>")
    long countSku(@Param("orgId") Long orgId);

    /** 库存总量（件，按组织隔离） */
    @Select("<script>" +
            "SELECT IFNULL(SUM(qty), 0) FROM inventory " +
            "<where>" +
            "<if test='orgId != null'> org_id = #{orgId}</if>" +
            "</where>" +
            "</script>")
    long sumStockQty(@Param("orgId") Long orgId);

    /** 未处理预警数（按组织隔离；alert_record 无 org_id，join sku 反查） */
    @Select("<script>" +
            "SELECT COUNT(*) FROM alert_record ar " +
            "LEFT JOIN sku s ON s.id = ar.sku_id " +
            "<where>" +
            "ar.handled = 1 " +
            "<if test='orgId != null'> AND s.org_id = #{orgId}</if>" +
            "</where>" +
            "</script>")
    long countAlerts(@Param("orgId") Long orgId);

    /** 今日入库量（按组织隔离） */
    @Select("<script>" +
            "SELECT IFNULL(SUM(qty), 0) FROM inventory_log " +
            "WHERE op_type = 'IN' AND DATE(create_time) = CURDATE() " +
            "<if test='orgId != null'> AND org_id = #{orgId}</if>" +
            "</script>")
    long sumTodayInbound(@Param("orgId") Long orgId);

    /** 今日出库量（按组织隔离） */
    @Select("<script>" +
            "SELECT IFNULL(SUM(qty), 0) FROM inventory_log " +
            "WHERE op_type = 'OUT' AND DATE(create_time) = CURDATE() " +
            "<if test='orgId != null'> AND org_id = #{orgId}</if>" +
            "</script>")
    long sumTodayOutbound(@Param("orgId") Long orgId);

    /** 近 N 天入库趋势：日期 + 数量（适配 ECharts 折线图，按组织隔离） */
    @Select("<script>" +
            "SELECT DATE_FORMAT(create_time, '%Y-%m-%d') AS date, IFNULL(SUM(qty), 0) AS qty " +
            "FROM inventory_log " +
            "WHERE op_type = 'IN' AND create_time >= DATE_SUB(CURDATE(), INTERVAL #{days} DAY) " +
            "<if test='orgId != null'> AND org_id = #{orgId}</if> " +
            "GROUP BY date ORDER BY date" +
            "</script>")
    List<Map<String, Object>> inboundTrend(@Param("days") int days, @Param("orgId") Long orgId);

    /** 近 N 天出库趋势（按组织隔离） */
    @Select("<script>" +
            "SELECT DATE_FORMAT(create_time, '%Y-%m-%d') AS date, IFNULL(SUM(qty), 0) AS qty " +
            "FROM inventory_log " +
            "WHERE op_type = 'OUT' AND create_time >= DATE_SUB(CURDATE(), INTERVAL #{days} DAY) " +
            "<if test='orgId != null'> AND org_id = #{orgId}</if> " +
            "GROUP BY date ORDER BY date" +
            "</script>")
    List<Map<String, Object>> outboundTrend(@Param("days") int days, @Param("orgId") Long orgId);

    /**
     * 库存周转率（简化公式：当日出库数量 / 平均库存），按组织隔离。
     * 简化说明：分母用当前库存总量近似"平均库存"；
     * 正式实现应基于每日库存快照表计算 (期初+期末)/2，并走数仓聚合。
     */
    @Select("<script>" +
            "SELECT DATE_FORMAT(l.create_time, '%Y-%m-%d') AS date, " +
            "       SUM(l.qty) AS outQty, " +
            "       ROUND(SUM(l.qty) / GREATEST(" +
            "           (SELECT IFNULL(SUM(i.qty), 0) FROM inventory i " +
            "            <where><if test='orgId != null'> i.org_id = #{orgId}</if></where>), 1), 4) AS turnover " +
            "FROM inventory_log l " +
            "WHERE l.op_type = 'OUT' " +
            "  AND l.create_time >= DATE_SUB(CURDATE(), INTERVAL #{days} DAY) " +
            "<if test='orgId != null'> AND l.org_id = #{orgId}</if> " +
            "GROUP BY date " +
            "ORDER BY date" +
            "</script>")
    List<Map<String, Object>> turnover(@Param("days") int days, @Param("orgId") Long orgId);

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
