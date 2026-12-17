package com.minichain.inventory.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.common.BizException;
import com.minichain.common.StateMachines;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.entity.OutboundOrder;
import com.minichain.inventory.entity.OutboundOrderItem;
import com.minichain.inventory.mapper.InventoryMapper;
import com.minichain.inventory.mapper.OutboundOrderItemMapper;
import com.minichain.inventory.mapper.OutboundOrderMapper;
import com.minichain.inventory.util.DistributedLockUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minichain.inventory.service.FefoPlanner.Allocation;

/**
 * 出库服务：FEFO 批次策略 + 扫码拣货 + 复核发货
 * <p>
 * FEFO（First Expired First Out）：优先出先过期的批次；
 * 无效期 SKU 退化为 FIFO（按入库时间先后）。库存变更均以分布式锁保护。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboundService {

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final OutboundOrderMapper orderMapper;
    private final OutboundOrderItemMapper itemMapper;
    private final InventoryMapper inventoryMapper;
    private final InboundService inboundService; // 复用 writeLog（同包可见）
    private final DistributedLockUtil lockUtil;
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());

    /**
     * 创建出库单（WAIT_PICK）
     */
    @Transactional
    public OutboundOrder create(OutboundOrder order, List<OutboundOrderItem> items) {
        order.setOutboundNo("OB" + LocalDateTime.now().format(NO_FMT)
                + ThreadLocalRandom.current().nextInt(100, 999));
        order.setStatus(StateMachines.OutboundStatus.WAIT_PICK.name());
        orderMapper.insert(order);
        for (OutboundOrderItem item : items) {
            item.setOrderId(order.getId());
            item.setPickedQty(0);
            itemMapper.insert(item);
        }
        return order;
    }

    /**
     * 扫码拣货（FEFO 分配批次 + 锁定库存）
     * <p>
     * 状态：WAIT_PICK -> PICKING；全部拣完 -> WAIT_REVIEW。
     * 锁定：lockedQty 增加，qty 不变（可售 = qty - lockedQty）。
     */
    @Transactional
    public void scanPick(Long outboundId, Long skuId, int qty, Long orgId) {
        if (qty <= 0) {
            throw new BizException("拣货数量必须大于 0");
        }
        OutboundOrder order = orderMapper.selectById(outboundId);
        if (order == null) {
            throw new BizException("出库单不存在");
        }
        StateMachines.OutboundStatus status = StateMachines.OutboundStatus.valueOf(order.getStatus());
        // 本服务内自行校验出库单流转（common 状态机未含出库校验方法）
        if (status != StateMachines.OutboundStatus.WAIT_PICK
                && status != StateMachines.OutboundStatus.PICKING) {
            throw new BizException("非法状态流转: " + status + " -> PICKING");
        }

        OutboundOrderItem item = itemMapper.selectOne(Wrappers.<OutboundOrderItem>lambdaQuery()
                .eq(OutboundOrderItem::getOrderId, outboundId)
                .eq(OutboundOrderItem::getSkuId, skuId));
        if (item == null) {
            throw new BizException("出库单明细不存在, skuId=" + skuId);
        }
        if (item.getPickedQty() + qty > item.getQty()) {
            throw new BizException("拣货数量超过应拣数量");
        }

        // ===== 分布式锁：锁定库存 =====
        String lockKey = "outbound:sku:" + skuId;
        String token = lockUtil.lock(lockKey, Duration.ofSeconds(10), Duration.ofSeconds(5));
        if (token == null) {
            throw new BizException("获取库存锁失败，请稍后重试");
        }
        try {
            // ===== FEFO 批次分配（按组织隔离库存） =====
            int remaining = allocateFefo(item, qty, orgId);

            item.setPickedQty(item.getPickedQty() + qty);
            itemMapper.updateById(item);

            // 状态流转
            List<OutboundOrderItem> allItems = itemMapper.selectList(
                    Wrappers.<OutboundOrderItem>lambdaQuery().eq(OutboundOrderItem::getOrderId, outboundId));
            boolean allPicked = allItems.stream().allMatch(i -> i.getPickedQty() >= i.getQty());
            if (allPicked) {
                order.setStatus(StateMachines.OutboundStatus.WAIT_REVIEW.name());
            } else {
                order.setStatus(StateMachines.OutboundStatus.PICKING.name());
            }
            orderMapper.updateById(order);
            log.info("拣货完成部分, outboundNo={}, skuId={}, qty={}, 剩余未分配={}",
                    order.getOutboundNo(), skuId, qty, remaining);
        } finally {
            lockUtil.unlock(lockKey, token);
        }
    }

    /**
     * FEFO / FIFO 批次分配并锁定库存（使用 FefoPlanner 纯逻辑计算分配计划）
     *
     * @return 未能分配的数量（> 0 表示库存不足，抛异常回滚）
     */
    private int allocateFefo(OutboundOrderItem item, int qty, Long orgId) {
        // 只取有可用量的批次（按组织隔离）
        List<Inventory> batches = inventoryMapper.selectList(Wrappers.<Inventory>lambdaQuery()
                .eq(Inventory::getSkuId, item.getSkuId())
                .eq(orgId != null, Inventory::getOrgId, orgId)
                .apply("qty - locked_qty > 0"));

        // ===== FEFO 分配计划（纯逻辑，可单测） =====
        List<Allocation> allocations = FefoPlanner.plan(batches, qty);

        // 锁定各批次库存并写流水
        for (Allocation a : allocations) {
            Inventory batch = batches.stream()
                    .filter(b -> Objects.equals(b.getBatchNo(), a.getBatchNo()))
                    .findFirst().orElseThrow();
            batch.setLockedQty(batch.getLockedQty() + a.getQty());
            inventoryMapper.updateById(batch);

            inboundService.writeLog(item.getSkuId(), a.getBatchNo(), a.getLocationId(),
                    "LOCK", a.getQty(), item.getId().toString(), "拣货锁定", orgId);
        }

        // 记录完整分配明细（跨批次时发货逐批次扣减）
        try {
            item.setAllocDetail(objectMapper.writeValueAsString(allocations));
        } catch (Exception e) {
            throw new BizException("分配明细序列化失败: " + e.getMessage());
        }
        Allocation primary = allocations.get(0);
        item.setBatchNo(primary.getBatchNo());
        item.setLocationId(primary.getLocationId());
        item.setExpiryDate(primary.getExpiryDate());
        return 0;
    }

    /**
     * 复核发货：WAIT_REVIEW -> SHIPPED，扣减库存（qty 与 lockedQty 同减）
     */
    @Transactional
    public void ship(Long outboundId, Long orgId) {
        OutboundOrder order = orderMapper.selectById(outboundId);
        if (order == null) {
            throw new BizException("出库单不存在");
        }
        StateMachines.OutboundStatus status = StateMachines.OutboundStatus.valueOf(order.getStatus());
        if (status != StateMachines.OutboundStatus.WAIT_REVIEW) {
            throw new BizException("非法状态流转: " + status + " -> SHIPPED");
        }

        List<OutboundOrderItem> items = itemMapper.selectList(
                Wrappers.<OutboundOrderItem>lambdaQuery().eq(OutboundOrderItem::getOrderId, outboundId));
        for (OutboundOrderItem item : items) {
            // 解析 FEFO 完整分配明细（跨批次时逐批次扣减）
            List<Allocation> allocations = parseAllocations(item);

            String lockKey = "outbound:sku:" + item.getSkuId();
            String token = lockUtil.lock(lockKey, Duration.ofSeconds(10), Duration.ofSeconds(5));
            if (token == null) {
                throw new BizException("获取库存锁失败，请稍后重试");
            }
            try {
                for (Allocation a : allocations) {
                    Inventory inv = inventoryMapper.selectOne(Wrappers.<Inventory>lambdaQuery()
                            .eq(Inventory::getSkuId, item.getSkuId())
                            .eq(a.getBatchNo() != null, Inventory::getBatchNo, a.getBatchNo())
                            .isNull(a.getBatchNo() == null, Inventory::getBatchNo)
                            .eq(orgId != null, Inventory::getOrgId, orgId)
                            .eq(a.getLocationId() != null, Inventory::getLocationId, a.getLocationId()));
                    if (inv == null || inv.getQty() < a.getQty()) {
                        throw new BizException("发货异常：批次库存不足, batchNo=" + a.getBatchNo());
                    }
                    // 扣减：qty 与 lockedQty 同步减少（分布式锁保证并发安全）
                    inv.setQty(inv.getQty() - a.getQty());
                    inv.setLockedQty(inv.getLockedQty() - a.getQty());
                    inventoryMapper.updateById(inv);

                    inboundService.writeLog(item.getSkuId(), a.getBatchNo(), a.getLocationId(),
                            "OUT", a.getQty(), order.getOutboundNo(), "复核发货出库", orgId);
                }
            } finally {
                lockUtil.unlock(lockKey, token);
            }
        }
        order.setStatus(StateMachines.OutboundStatus.SHIPPED.name());
        orderMapper.updateById(order);
    }

    /**
     * 解析明细的 FEFO 分配 JSON（兼容旧数据：allocDetail 为空时退化为单批次扣减）
     */
    private List<Allocation> parseAllocations(OutboundOrderItem item) {
        if (item.getAllocDetail() != null && !item.getAllocDetail().isEmpty()) {
            try {
                return objectMapper.readValue(item.getAllocDetail(),
                        new TypeReference<List<Allocation>>() {
                        });
            } catch (Exception e) {
                throw new BizException("分配明细解析失败: " + e.getMessage());
            }
        }
        // 旧数据兜底：单批次
        return List.of(new Allocation(item.getBatchNo(), item.getLocationId(),
                item.getExpiryDate(), item.getPickedQty()));
    }
}
