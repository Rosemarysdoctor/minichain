package com.minichain.purchase.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.minichain.purchase.entity.PurchaseOrderItem;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface PurchaseOrderItemMapper extends BaseMapper<PurchaseOrderItem> {

    /**
     * 采购单明细视图：关联 SKU 名称/编码/单位，供详情页展示
     */
    @Select("SELECT poi.id, poi.order_id AS orderId, poi.sku_id AS skuId, " +
            "s.sku_code AS skuCode, s.name AS skuName, s.unit AS unit, " +
            "poi.qty, poi.price, poi.arrived_qty AS arrivedQty, " +
            "poi.create_time AS createTime " +
            "FROM purchase_order_item poi " +
            "LEFT JOIN sku s ON s.id = poi.sku_id " +
            "WHERE poi.order_id = #{orderId} " +
            "ORDER BY poi.id ASC")
    List<Map<String, Object>> selectItemView(@Param("orderId") Long orderId);
}
