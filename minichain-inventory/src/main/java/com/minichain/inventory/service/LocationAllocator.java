package com.minichain.inventory.service;

import com.minichain.inventory.entity.WarehouseLocation;

/**
 * 库位分配策略接口（策略模式）
 * <p>
 * 不同仓库可替换实现：规则分配 / 就近分配 / AI 动态分配等。
 */
public interface LocationAllocator {

    /**
     * 为入库商品推荐最优库位
     *
     * @param categoryId SKU 类目 ID（用于按品类分区）
     * @param skuId      SKU ID
     * @param qty        入库数量
     * @return 推荐库位，无可用库位返回 null
     */
    WarehouseLocation recommend(Long categoryId, Long skuId, int qty);
}
