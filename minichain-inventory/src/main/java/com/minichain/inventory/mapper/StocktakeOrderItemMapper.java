package com.minichain.inventory.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.minichain.inventory.entity.StocktakeOrderItem;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface StocktakeOrderItemMapper extends BaseMapper<StocktakeOrderItem> {

    /**
     * 盘点明细视图（关联 sku 名称、库位编码），供 PDA 盘点录入展示
     */
    @Select("SELECT i.id, i.sku_id AS skuId, s.name AS skuName, i.batch_no AS batchNo, " +
            "wl.location_code AS locationCode, i.system_qty AS systemQuantity, " +
            "IFNULL(i.actual_qty, i.system_qty) AS actualQuantity " +
            "FROM stocktake_order_item i " +
            "LEFT JOIN sku s ON s.id = i.sku_id " +
            "LEFT JOIN warehouse_location wl ON wl.id = i.location_id " +
            "WHERE i.order_id = #{orderId} " +
            "ORDER BY i.id")
    List<Map<String, Object>> listItems(@Param("orderId") Long orderId);
}
