package com.minichain.purchase.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.minichain.purchase.mapper.InventorySyncMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 库存同步服务：商户「确认收货」后，把到货数量真正写入库存表与流水表。
 * <p>
 * 跨服务直查同库（与 report 模块做法一致），避免「确认收货只改状态、不增库存」的断层。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InventorySyncService {

    private final InventorySyncMapper syncMapper;

    /**
     * 入库：累加/新建库存记录 + 写 IN 流水
     *
     * @param orgId   组织 ID
     * @param skuId   SKU ID
     * @param batchNo 批次号（可空）
     * @param qty     入库数量
     * @param bizNo   关联单号（入库单号）
     * @param remark  备注
     */
    public void inbound(Long orgId, Long skuId, String batchNo, int qty, String bizNo, String remark) {
        if (qty <= 0) {
            return;
        }
        // 找该组织默认库位（货默认放入第一个可用库位）
        Long locationId = syncMapper.findLocationId(orgId);

        Map<String, Object> exist = syncMapper.findInventory(orgId, skuId, batchNo, locationId);
        if (exist != null && !exist.isEmpty()) {
            Long invId = ((Number) exist.get("id")).longValue();
            syncMapper.increaseQty(invId, qty);
        } else {
            syncMapper.insertInventory(IdWorker.getId(), orgId, skuId, batchNo, locationId, qty);
        }

        syncMapper.insertLog(IdWorker.getId(), orgId, skuId, batchNo, locationId, qty, bizNo, remark);
        log.info("确认收货入库, orgId={}, skuId={}, qty={}, bizNo={}, locationId={}", orgId, skuId, qty, bizNo, locationId);
    }
}
