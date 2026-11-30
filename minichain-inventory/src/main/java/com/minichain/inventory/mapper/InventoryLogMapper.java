package com.minichain.inventory.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.minichain.inventory.entity.InventoryLog;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

public interface InventoryLogMapper extends BaseMapper<InventoryLog> {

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
