package com.minichain.inventory.service;

import com.minichain.common.BizException;
import com.minichain.inventory.entity.Inventory;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * FEFO 批次分配计划器（纯逻辑，无副作用，可独立单元测试）
 * <p>
 * 规则（对应 SRS 4.3 出库批次策略）：
 * 1. FEFO：先过期先出，按 expiryDate 升序，无有效期批次排最后；
 * 2. FIFO：效期相同或均无效期时，按入库时间（createTime）升序；
 * 3. 只从"可用量 = qty - lockedQty > 0"的批次分配；
 * 4. 数量不足时抛出业务异常（由调用方回滚事务）。
 */
public final class FefoPlanner {

    private FefoPlanner() {
    }

    /** 单个批次的分配结果 */
    @Data
    @NoArgsConstructor  // Jackson 反序列化 allocDetail 需要无参构造器（否则 ship 解析失败）
    @AllArgsConstructor
    public static class Allocation {
        private String batchNo;
        private Long locationId;
        private java.time.LocalDate expiryDate;
        private int qty;
    }

    /**
     * 生成 FEFO 分配计划
     *
     * @param batches 该 SKU 的候选批次（可用量 > 0）
     * @param qty     需要分配的数量
     * @return 按批次顺序的分配明细（可能跨多个批次）
     * @throws BizException 可用量不足时抛出
     */
    public static List<Allocation> plan(List<Inventory> batches, int qty) {
        if (qty <= 0) {
            throw new BizException("分配数量必须大于 0");
        }

        // 防御性排序：SQL 已 ORDER BY，这里保证纯逻辑可独立测试
        List<Inventory> sorted = new ArrayList<>(batches);
        sorted.sort(Comparator
                .comparing(Inventory::getExpiryDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Inventory::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder())));

        List<Allocation> plan = new ArrayList<>();
        int remaining = qty;
        for (Inventory batch : sorted) {
            if (remaining <= 0) {
                break;
            }
            int available = batch.getQty() - batch.getLockedQty();
            int allocate = Math.min(available, remaining);
            if (allocate <= 0) {
                continue;
            }
            plan.add(new Allocation(batch.getBatchNo(), batch.getLocationId(),
                    batch.getExpiryDate(), allocate));
            remaining -= allocate;
        }
        if (remaining > 0) {
            throw new BizException("库存不足，缺口 " + remaining + " 件");
        }
        return plan;
    }
}
