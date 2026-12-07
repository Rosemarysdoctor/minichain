package com.minichain.inventory.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.inventory.entity.InventoryLog;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface InventoryLogMapper extends BaseMapper<InventoryLog> {

    /**
     * 库存流水分页视图：关联 SKU 名称/编码、库位编码，供管理后台台账页展示
     */
    @Select("<script>" +
            "SELECT lg.id, lg.sku_id AS skuId, s.sku_code AS skuCode, s.name AS skuName, " +
            "lg.batch_no AS batchNo, lg.location_id AS locationId, wl.location_code AS locationCode, " +
            "lg.op_type AS opType, lg.qty, lg.biz_no AS bizNo, lg.remark, lg.create_time AS createTime " +
            "FROM inventory_log lg " +
            "LEFT JOIN sku s ON s.id = lg.sku_id " +
            "LEFT JOIN warehouse_location wl ON wl.id = lg.location_id " +
            "<where>" +
            "<if test='orgId != null'> AND lg.org_id = #{orgId}</if>" +
            "<if test='skuId != null'> AND lg.sku_id = #{skuId}</if>" +
            "<if test='opType != null and opType != \"\"'> AND lg.op_type = #{opType}</if>" +
            "<if test='bizNo != null and bizNo != \"\"'> AND lg.biz_no = #{bizNo}</if>" +
            "<if test='beginDate != null and beginDate != \"\"'> AND lg.create_time &gt;= #{beginDate}</if>" +
            "<if test='endDate != null and endDate != \"\"'> AND lg.create_time &lt;= #{endDate}</if>" +
            "</where>" +
            "ORDER BY lg.create_time DESC, lg.id DESC" +
            "</script>")
    List<Map<String, Object>> selectLogView(Page<?> page,
                                            @Param("orgId") Long orgId,
                                            @Param("skuId") Long skuId,
                                            @Param("opType") String opType,
                                            @Param("bizNo") String bizNo,
                                            @Param("beginDate") String beginDate,
                                            @Param("endDate") String endDate);

    /** 某批次库位最近一次出入库时间（呆滞预警用） */
    @Select("""
            SELECT sku_id AS skuId, batch_no AS batchNo, MAX(create_time) AS lastTime
            FROM inventory_log
            WHERE op_type IN ('IN', 'OUT')
            GROUP BY sku_id, batch_no
            """)
    List<Map<String, Object>> selectLastMoveTime();

    /** 库位占用统计（库位分配用） */
    @Select("""
            SELECT location_id AS locationId, IFNULL(SUM(qty), 0) AS usedQty
            FROM inventory
            GROUP BY location_id
            """)
    List<Map<String, Object>> selectLocationUsedQty();
}
