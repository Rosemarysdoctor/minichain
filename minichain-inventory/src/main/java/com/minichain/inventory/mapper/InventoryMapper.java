package com.minichain.inventory.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.inventory.entity.Inventory;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface InventoryMapper extends BaseMapper<Inventory> {

    /**
     * 库存分页视图（关联 sku 名称/编码、库位编码），供管理后台库存页展示
     */
    @Select("<script>" +
            "SELECT i.id, i.sku_id AS skuId, s.sku_code AS skuCode, s.name AS skuName, " +
            "i.batch_no AS batchNo, i.expiry_date AS expireDate, " +
            "wl.location_code AS locationCode, i.qty AS quantity, i.locked_qty AS lockedQuantity " +
            "FROM inventory i " +
            "LEFT JOIN sku s ON s.id = i.sku_id " +
            "LEFT JOIN warehouse_location wl ON wl.id = i.location_id " +
            "<where>" +
            "<if test='orgId != null'> AND i.org_id = #{orgId}</if>" +
            "<if test='skuId != null'> AND i.sku_id = #{skuId}</if>" +
            "<if test='batchNo != null and batchNo != \"\"'> AND i.batch_no = #{batchNo}</if>" +
            "<if test='locationCode != null and locationCode != \"\"'> AND wl.location_code = #{locationCode}</if>" +
            "</where>" +
            "ORDER BY i.expiry_date ASC" +
            "</script>")
    List<Map<String, Object>> selectInventoryView(Page<?> page,
                                                  @Param("orgId") Long orgId,
                                                  @Param("skuId") Long skuId,
                                                  @Param("batchNo") String batchNo,
                                                  @Param("locationCode") String locationCode);
}
