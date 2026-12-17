package com.minichain.purchase.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Map;

/**
 * 库存同步 Mapper（跨服务直查同库，与 report 模块做法一致）。
 * <p>
 * 商户「确认收货」后，把到货数量真正写入 inventory 库存表 + inventory_log 流水，
 * 保证库存查询 / 流水 / 数据大屏 / 仓库管理都能看到数据。
 */
@Mapper
public interface InventorySyncMapper {

    /** 找该组织第一个可用库位（确认收货时货默认放入） */
    @Select("SELECT id FROM warehouse_location WHERE org_id = #{orgId} AND status = 1 ORDER BY id LIMIT 1")
    Long findLocationId(@Param("orgId") Long orgId);

    /** 按 (org, sku, 批次, 库位) 查库存记录（NULL 安全等于，兼容 batch_no/location_id 为 null） */
    @Select("SELECT id, qty FROM inventory " +
            "WHERE org_id = #{orgId} AND sku_id = #{skuId} " +
            "AND (batch_no <=> #{batchNo}) AND (location_id <=> #{locationId}) " +
            "LIMIT 1")
    Map<String, Object> findInventory(@Param("orgId") Long orgId,
                                      @Param("skuId") Long skuId,
                                      @Param("batchNo") String batchNo,
                                      @Param("locationId") Long locationId);

    /** 累加现有库存数量 */
    @Update("UPDATE inventory SET qty = qty + #{qty}, update_time = NOW() WHERE id = #{id}")
    int increaseQty(@Param("id") Long id, @Param("qty") int qty);

    /** 插入新库存记录 */
    @Insert("INSERT INTO inventory(id, org_id, sku_id, batch_no, location_id, qty, locked_qty, min_qty, create_time, update_time) " +
            "VALUES(#{id}, #{orgId}, #{skuId}, #{batchNo}, #{locationId}, #{qty}, 0, 0, NOW(), NOW())")
    int insertInventory(@Param("id") Long id,
                        @Param("orgId") Long orgId,
                        @Param("skuId") Long skuId,
                        @Param("batchNo") String batchNo,
                        @Param("locationId") Long locationId,
                        @Param("qty") int qty);

    /** 写库存流水（IN 入库） */
    @Insert("INSERT INTO inventory_log(id, org_id, sku_id, batch_no, location_id, op_type, qty, biz_no, remark, create_time) " +
            "VALUES(#{id}, #{orgId}, #{skuId}, #{batchNo}, #{locationId}, 'IN', #{qty}, #{bizNo}, #{remark}, NOW())")
    int insertLog(@Param("id") Long id,
                  @Param("orgId") Long orgId,
                  @Param("skuId") Long skuId,
                  @Param("batchNo") String batchNo,
                  @Param("locationId") Long locationId,
                  @Param("qty") int qty,
                  @Param("bizNo") String bizNo,
                  @Param("remark") String remark);
}
