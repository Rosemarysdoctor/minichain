package com.minichain.inventory.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.minichain.inventory.entity.OutboundOrderItem;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface OutboundOrderItemMapper extends BaseMapper<OutboundOrderItem> {

    /**
     * 出库单拣货明细视图（关联 sku 名称、库位编码），供 PDA 扫码出库展示
     */
    @Select("SELECT i.id, i.sku_id AS skuId, s.name AS skuName, s.barcode AS barcode, " +
            "i.batch_no AS batchNo, wl.location_code AS locationCode, " +
            "i.qty AS quantity, IFNULL(i.picked_qty, 0) AS picked " +
            "FROM outbound_order_item i " +
            "LEFT JOIN sku s ON s.id = i.sku_id " +
            "LEFT JOIN warehouse_location wl ON wl.id = i.location_id " +
            "WHERE i.order_id = #{orderId} " +
            "ORDER BY i.id")
    List<Map<String, Object>> listPickItems(@Param("orderId") Long orderId);
}
