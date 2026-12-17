package com.minichain.inventory.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.common.BizException;
import com.minichain.common.StateMachines;
import com.minichain.inventory.entity.InboundReceipt;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.entity.InventoryLog;
import com.minichain.inventory.entity.WarehouseLocation;
import com.minichain.inventory.mapper.InboundReceiptMapper;
import com.minichain.inventory.mapper.InventoryLogMapper;
import com.minichain.inventory.mapper.InventoryMapper;
import com.minichain.inventory.mapper.WarehouseLocationMapper;
import com.minichain.inventory.util.DistributedLockUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 入库服务：扫码收货 + 智能库位分配 + 上架
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InboundService {

    private final InventoryMapper inventoryMapper;
    private final InventoryLogMapper logMapper;
    private final InboundReceiptMapper receiptMapper;
    private final WarehouseLocationMapper locationMapper;
    private final LocationAllocator locationAllocator;
    private final DistributedLockUtil lockUtil;

    /**
     * 扫码入库（收货 + 上架）
     * <p>
     * 流程：分布式锁包裹（防并发超卖/超入）-> 校验收货单与数量 ->
     * 按策略推荐库位 -> 增加 qty -> 写库存流水。
     *
     * @param receiptId  收货单 ID
     * @param skuId      SKU
     * @param batchNo    批次号（批次管理 SKU 必填）
     * @param expiryDate 效期
     * @param qty        本次入库数量
     */
    @Transactional
    public InboundReceipt scanInbound(Long receiptId, Long skuId, String batchNo,
                                      LocalDate expiryDate, int qty, Long orgId) {
        if (qty <= 0) {
            throw new BizException("入库数量必须大于 0");
        }
        // ===== 分布式锁：同一 SKU 的库存变更串行化 =====
        String lockKey = "inbound:sku:" + skuId;
        String token = lockUtil.lock(lockKey, Duration.ofSeconds(10), Duration.ofSeconds(5));
        if (token == null) {
            throw new BizException("获取库存锁失败，请稍后重试");
        }
        try {
            InboundReceipt receipt = receiptMapper.selectById(receiptId);
            if (receipt == null) {
                throw new BizException("收货单不存在: " + receiptId);
            }
            if (StateMachines.InboundStatus.FINISHED.name().equals(receipt.getStatus())) {
                throw new BizException("收货单已完成入库");
            }

            // ===== 智能库位分配（策略模式，按组织隔离） =====
            WarehouseLocation location = locationAllocator.recommend(null, skuId, qty, orgId);
            if (location == null) {
                // TODO 所有库位满时：抛异常或走临时区（STAGING），骨架抛异常
                throw new BizException("无可用库位，请联系仓库管理员");
            }

            // 定位或初始化库存记录（SKU + 批次 + 库位 唯一）
            Inventory inv = inventoryMapper.selectOne(Wrappers.<Inventory>lambdaQuery()
                    .eq(Inventory::getSkuId, skuId)
                    .eq(Inventory::getBatchNo, batchNo)
                    .eq(Inventory::getLocationId, location.getId())
                    .eq(orgId != null, Inventory::getOrgId, orgId));
            if (inv == null) {
                inv = new Inventory();
                inv.setOrgId(orgId);
                inv.setSkuId(skuId);
                inv.setBatchNo(batchNo);
                inv.setExpiryDate(expiryDate);
                inv.setLocationId(location.getId());
                inv.setQty(qty);
                inv.setLockedQty(0);
                inv.setMinQty(0);
                inventoryMapper.insert(inv);
            } else {
                inv.setQty(inv.getQty() + qty);
                inventoryMapper.updateById(inv);
            }

            // 写库存流水
            writeLog(skuId, batchNo, location.getId(), "IN", qty,
                    receipt.getReceiptNo(), "扫码入库上架", orgId);

            // 收货单状态流转：WAIT_RECEIVE -> RECEIVING
            // TODO 全部明细收齐后应置 PUTAWAY / FINISHED（需入库单明细表支持）
            receipt.setStatus(StateMachines.InboundStatus.RECEIVING.name());
            receiptMapper.updateById(receipt);
            return receipt;
        } finally {
            lockUtil.unlock(lockKey, token);
        }
    }

    void writeLog(Long skuId, String batchNo, Long locationId, String opType,
                  int qty, String bizNo, String remark) {
        writeLog(skuId, batchNo, locationId, opType, qty, bizNo, remark, null);
    }

    void writeLog(Long skuId, String batchNo, Long locationId, String opType,
                  int qty, String bizNo, String remark, Long orgId) {
        InventoryLog logEntry = new InventoryLog();
        logEntry.setOrgId(orgId);
        logEntry.setSkuId(skuId);
        logEntry.setBatchNo(batchNo);
        logEntry.setLocationId(locationId);
        logEntry.setOpType(opType);
        logEntry.setQty(qty);
        logEntry.setBizNo(bizNo);
        logEntry.setRemark(remark);
        logMapper.insert(logEntry);
    }

    /**
     * 直接入库（无需收货单）：PDA 扫码商品 + 指定/推荐库位后上架
     * <p>
     * 供 PDA 端独立入库作业使用，绕过采购收货单流程。
     */
    @Transactional
    public void directInbound(Long skuId, String batchNo, String locationCode, int qty, Long orgId) {
        if (qty <= 0) {
            throw new BizException("入库数量必须大于 0");
        }
        String lockKey = "inbound:sku:" + skuId;
        String token = lockUtil.lock(lockKey, Duration.ofSeconds(10), Duration.ofSeconds(5));
        if (token == null) {
            throw new BizException("获取库存锁失败，请稍后重试");
        }
        try {
            // 按库位编码定位，未指定则智能推荐
            WarehouseLocation location = null;
            if (locationCode != null && !locationCode.isBlank()) {
                location = locationMapper.selectOne(Wrappers.<WarehouseLocation>lambdaQuery()
                        .eq(WarehouseLocation::getLocationCode, locationCode));
            }
            if (location == null) {
                location = locationAllocator.recommend(null, skuId, qty, orgId);
            }
            if (location == null) {
                throw new BizException("无可用库位，请联系仓库管理员");
            }

            Inventory inv = inventoryMapper.selectOne(Wrappers.<Inventory>lambdaQuery()
                    .eq(Inventory::getSkuId, skuId)
                    .eq(Inventory::getBatchNo, batchNo)
                    .eq(Inventory::getLocationId, location.getId())
                    .eq(orgId != null, Inventory::getOrgId, orgId));
            if (inv == null) {
                inv = new Inventory();
                inv.setOrgId(orgId);
                inv.setSkuId(skuId);
                inv.setBatchNo(batchNo);
                inv.setLocationId(location.getId());
                inv.setQty(qty);
                inv.setLockedQty(0);
                inv.setMinQty(0);
                inventoryMapper.insert(inv);
            } else {
                inv.setQty(inv.getQty() + qty);
                inventoryMapper.updateById(inv);
            }
            writeLog(skuId, batchNo, location.getId(), "IN", qty,
                    "DIRECT-" + System.currentTimeMillis(), "PDA 直接入库上架", orgId);
        } finally {
            lockUtil.unlock(lockKey, token);
        }
    }
}
