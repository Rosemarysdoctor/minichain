package com.minichain.inventory.service;

import com.minichain.inventory.entity.WarehouseLocation;

import java.util.List;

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
     * @param orgId      所属组织 ID（多租户隔离，超管可空）
     * @return 推荐库位，无可用库位返回 null
     */
    WarehouseLocation recommend(Long categoryId, Long skuId, int qty, Long orgId);

    /**
     * 为入库商品推荐候选库位列表（按热度降序，供前端展示/选择）
     *
     * @param categoryId SKU 类目 ID（可空）
     * @param skuId      SKU ID
     * @param qty        入库数量
     * @param orgId      所属组织 ID（多租户隔离，超管可空）
     * @return 推荐库位列表，无可用库位返回空列表
     */
    List<WarehouseLocation> recommendList(Long categoryId, Long skuId, int qty, Long orgId);
}
