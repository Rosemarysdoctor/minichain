package com.minichain.inventory.service;

import com.minichain.common.BizException;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.service.FefoPlanner.Allocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FEFO 批次分配计划器单元测试（纯逻辑，不依赖 Spring 上下文）
 */
class FefoPlannerTest {

    private Inventory batch(String no, Integer minQtyAvailable, LocalDate expiry, LocalDateTime inTime) {
        // 便捷构造：qty - lockedQty = available
        Inventory inv = new Inventory();
        inv.setBatchNo(no);
        inv.setExpiryDate(expiry);
        inv.setCreateTime(inTime);
        inv.setQty(minQtyAvailable);
        inv.setLockedQty(0);
        return inv;
    }

    @Test
    @DisplayName("FEFO：先过期先出，效期早的批次先分配")
    void shouldAllocateEarliestExpiryFirst() {
        List<Inventory> batches = Arrays.asList(
                batch("B2026-03", 50, LocalDate.of(2026, 3, 1), LocalDateTime.now()),
                batch("B2026-01", 50, LocalDate.of(2026, 1, 1), LocalDateTime.now()),
                batch("B2026-02", 50, LocalDate.of(2026, 2, 1), LocalDateTime.now()));

        List<Allocation> plan = FefoPlanner.plan(batches, 10);

        assertEquals(1, plan.size());
        assertEquals("B2026-01", plan.get(0).getBatchNo());
        assertEquals(10, plan.get(0).getQty());
    }

    @Test
    @DisplayName("FEFO + FIFO：效期相同的批次按入库时间先后分配")
    void shouldFallBackToFifoWhenSameExpiry() {
        LocalDateTime t1 = LocalDateTime.of(2026, 1, 1, 8, 0);
        LocalDateTime t2 = LocalDateTime.of(2026, 1, 2, 8, 0);
        List<Inventory> batches = Arrays.asList(
                batch("后入库", 50, LocalDate.of(2026, 6, 1), t2),
                batch("先入库", 50, LocalDate.of(2026, 6, 1), t1));

        List<Allocation> plan = FefoPlanner.plan(batches, 5);

        assertEquals("先入库", plan.get(0).getBatchNo());
    }

    @Test
    @DisplayName("无效期批次：排最后，退化按 FIFO 入库时间分配")
    void shouldPutNoExpiryLast() {
        LocalDateTime early = LocalDateTime.of(2026, 1, 1, 8, 0);
        List<Inventory> batches = Arrays.asList(
                batch("无效期", 50, null, early),
                batch("有效期", 50, LocalDate.of(2026, 1, 15), LocalDateTime.now().plusDays(1)));

        List<Allocation> plan = FefoPlanner.plan(batches, 5);

        assertEquals("有效期", plan.get(0).getBatchNo());
    }

    @Test
    @DisplayName("跨批次分配：单批次不够时自动拆分到多个批次")
    void shouldSplitAcrossBatches() {
        List<Inventory> batches = Arrays.asList(
                batch("B-early", 30, LocalDate.of(2026, 1, 1), LocalDateTime.now()),
                batch("B-mid", 30, LocalDate.of(2026, 2, 1), LocalDateTime.now()),
                batch("B-late", 30, LocalDate.of(2026, 3, 1), LocalDateTime.now()));

        List<Allocation> plan = FefoPlanner.plan(batches, 70);

        assertEquals(3, plan.size());
        assertEquals("B-early", plan.get(0).getBatchNo());
        assertEquals(30, plan.get(0).getQty());
        assertEquals("B-mid", plan.get(1).getBatchNo());
        assertEquals("B-late", plan.get(2).getBatchNo());
        assertEquals(10, plan.get(2).getQty());
    }

    @Test
    @DisplayName("锁定量的批次不参与分配：只分配可用量 qty - lockedQty")
    void shouldSkipLockedBatches() {
        Inventory locked = batch("全锁定", 50, LocalDate.of(2026, 1, 1), LocalDateTime.now());
        locked.setLockedQty(50); // 可用量 0
        Inventory free = batch("可分配", 50, LocalDate.of(2026, 2, 1), LocalDateTime.now());

        List<Allocation> plan = FefoPlanner.plan(Arrays.asList(locked, free), 10);

        assertEquals(1, plan.size());
        assertEquals("可分配", plan.get(0).getBatchNo());
    }

    @Test
    @DisplayName("库存不足：抛出业务异常且提示缺口数量")
    void shouldThrowWhenInsufficientStock() {
        List<Inventory> batches = Collections.singletonList(
                batch("B-1", 5, LocalDate.of(2026, 1, 1), LocalDateTime.now()));

        BizException e = assertThrows(BizException.class,
                () -> FefoPlanner.plan(batches, 10));
        assertTrue(e.getMessage().contains("缺口 5"));
    }

    @Test
    @DisplayName("非法入参：分配数量小于等于 0 抛异常")
    void shouldThrowWhenQtyNotPositive() {
        List<Inventory> batches = Collections.singletonList(
                batch("B-1", 50, LocalDate.of(2026, 1, 1), LocalDateTime.now()));

        assertThrows(BizException.class, () -> FefoPlanner.plan(batches, 0));
        assertThrows(BizException.class, () -> FefoPlanner.plan(batches, -1));
    }

    @Test
    @DisplayName("边界：恰好分配完库存时不抛异常")
    void shouldPassWhenExactMatch() {
        List<Inventory> batches = Collections.singletonList(
                batch("B-1", 100, LocalDate.of(2026, 1, 1), LocalDateTime.now()));

        List<Allocation> plan = FefoPlanner.plan(batches, 100);

        assertEquals(100, plan.get(0).getQty());
    }
}
