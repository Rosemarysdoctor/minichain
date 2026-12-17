package com.minichain.inventory.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.inventory.entity.AlertRecord;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface AlertRecordMapper extends BaseMapper<AlertRecord> {

    /**
     * 预警富字段视图：join SKU / 库位 / 仓库 / 库存，返回管理后台预警页所需字段。
     * 按组织隔离；alertType 可选过滤。
     */
    @Select("<script>" +
            "SELECT ar.id, ar.alert_type AS alertType, ar.handled, ar.message, " +
            "ar.sku_id AS skuId, s.sku_code AS skuCode, s.name AS skuName, " +
            "ar.batch_no AS batchNo, wl.location_code AS locationCode, w.wh_name AS warehouseName, " +
            "inv.qty AS quantity, inv.min_qty AS minStock, inv.expiry_date AS expireDate, " +
            "DATEDIFF(inv.expiry_date, CURDATE()) AS remainDays, " +
            "(SELECT MAX(l.create_time) FROM inventory_log l WHERE l.sku_id = ar.sku_id AND l.op_type = 'OUT') AS lastOutboundDate, " +
            "DATEDIFF(CURDATE(), (SELECT MAX(l.create_time) FROM inventory_log l WHERE l.sku_id = ar.sku_id AND l.op_type = 'OUT')) AS idleDays, " +
            "CASE ar.alert_type WHEN 'EXPIRING' THEN 'HIGH' WHEN 'LOW_STOCK' THEN 'MEDIUM' WHEN 'STAGNANT' THEN 'MEDIUM' ELSE 'LOW' END AS level, " +
            "ar.create_time AS createdAt " +
            "FROM alert_record ar " +
            "LEFT JOIN sku s ON s.id = ar.sku_id " +
            "LEFT JOIN warehouse_location wl ON wl.id = ar.location_id " +
            "LEFT JOIN warehouse w ON w.id = wl.warehouse_id " +
            "LEFT JOIN inventory inv ON inv.sku_id = ar.sku_id AND (inv.batch_no &lt;=&gt; ar.batch_no) AND (inv.location_id &lt;=&gt; ar.location_id) " +
            "<where>" +
            "<if test='orgId != null'> ar.org_id = #{orgId}</if>" +
            "<if test='alertType != null and alertType != \"\"'> AND ar.alert_type = #{alertType}</if>" +
            "</where>" +
            "ORDER BY ar.create_time DESC, ar.id DESC" +
            "</script>")
    List<Map<String, Object>> selectAlertView(Page<?> page,
                                              @Param("orgId") Long orgId,
                                              @Param("alertType") String alertType);
}
