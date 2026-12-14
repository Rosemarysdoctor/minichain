package com.minichain.inventory.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.common.BizException;
import com.minichain.common.StateMachines;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.entity.InventoryLog;
import com.minichain.inventory.entity.StocktakeOrder;
import com.minichain.inventory.entity.StocktakeOrderItem;
import com.minichain.inventory.mapper.InventoryLogMapper;
import com.minichain.inventory.mapper.InventoryMapper;
import com.minichain.inventory.mapper.StocktakeOrderItemMapper;
import com.minichain.inventory.mapper.StocktakeOrderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 盘点服务：创建盘点 -> PDA 实盘 -> 差异复核 -> 调整库存
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StocktakeService {

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final StocktakeOrderMapper orderMapper;
    private final StocktakeOrderItemMapper itemMapper;
    private final InventoryMapper inventoryMapper;
    private final InventoryLogMapper logMapper;

    /**
     * 创建盘点任务：按库区快照当前账面库存生成盘点明细（WAIT_COUNT）
     */
    @Transactional
    public StocktakeOrder create(String zone, String remark, Long orgId) {
        StocktakeOrder order = new StocktakeOrder();
        order.setStocktakeNo("ST" + LocalDateTime.now().format(NO_FMT)
                + ThreadLocalRandom.current().nextInt(100, 999));
        order.setZone(zone);
        order.setRemark(remark);
        order.setOrgId(orgId);
        order.setStatus(StateMachines.StocktakeStatus.WAIT_COUNT.name());
        orderMapper.insert(order);

        // 快照账面库存为盘点明细（按组织隔离）
        // TODO 按库区盘点需关联 warehouse_location 按 zone 过滤，骨架简化为全量库存快照
        List<Inventory> snapshot = inventoryMapper.selectList(
                Wrappers.<Inventory>lambdaQuery()
                        .ne(Inventory::getQty, 0)
                        .eq(orgId != null, Inventory::getOrgId, orgId));
        for (Inventory inv : snapshot) {
            StocktakeOrderItem item = new StocktakeOrderItem();
            item.setOrderId(order.getId());
            item.setSkuId(inv.getSkuId());
            item.setBatchNo(inv.getBatchNo());
            item.setLocationId(inv.getLocationId());
            item.setSystemQty(inv.getQty());
            item.setDiffQty(0);
            itemMapper.insert(item);
        }
        return order;
    }

    /**
     * PDA 提交盘点结果：WAIT_COUNT/COUNTING -> WAIT_REVIEW，计算差异
     * 请求体：{ "itemId": actualQty, ... }
     */
    @Transactional
    public void submitResult(Long stocktakeId, Map<Long, Integer> actualMap) {
        StocktakeOrder order = orderMapper.selectById(stocktakeId);
        if (order == null) {
            throw new BizException("盘点单不存在");
        }
        StateMachines.StocktakeStatus status = StateMachines.StocktakeStatus.valueOf(order.getStatus());
        if (status != StateMachines.StocktakeStatus.WAIT_COUNT
                && status != StateMachines.StocktakeStatus.COUNTING) {
            throw new BizException("非法状态流转: " + status + " -> WAIT_REVIEW");
        }

        List<StocktakeOrderItem> items = itemMapper.selectList(
                Wrappers.<StocktakeOrderItem>lambdaQuery().eq(StocktakeOrderItem::getOrderId, stocktakeId));
        for (StocktakeOrderItem item : items) {
            Integer actual = actualMap.get(item.getId());
            if (actual != null) {
                item.setActualQty(actual);
                item.setDiffQty(actual - item.getSystemQty());
                itemMapper.updateById(item);
            }
        }
        order.setStatus(StateMachines.StocktakeStatus.WAIT_REVIEW.name());
        orderMapper.updateById(order);
    }

    /**
     * 差异复核：approved=true -> FINISHED 并按差异调整库存；否则退回盘点中
     */
    @Transactional
    public void review(Long stocktakeId, boolean approved, String reviewer, Long orgId) {
        StocktakeOrder order = orderMapper.selectById(stocktakeId);
        if (order == null) {
            throw new BizException("盘点单不存在");
        }
        if (!StateMachines.StocktakeStatus.WAIT_REVIEW.name().equals(order.getStatus())) {
            throw new BizException("盘点单不在待复核状态");
        }

        if (approved) {
            // 按差异调整库存
            List<StocktakeOrderItem> items = itemMapper.selectList(
                    Wrappers.<StocktakeOrderItem>lambdaQuery().eq(StocktakeOrderItem::getOrderId, stocktakeId));
            for (StocktakeOrderItem item : items) {
                int diff = item.getDiffQty() == null ? 0 : item.getDiffQty();
                if (diff == 0) {
                    continue;
                }
                Inventory inv = inventoryMapper.selectOne(Wrappers.<Inventory>lambdaQuery()
                        .eq(Inventory::getSkuId, item.getSkuId())
                        .eq(Inventory::getBatchNo, item.getBatchNo())
                        .eq(orgId != null, Inventory::getOrgId, orgId)
                        .eq(item.getLocationId() != null, Inventory::getLocationId, item.getLocationId()));
                if (inv == null) {
                    throw new BizException("库存记录不存在, skuId=" + item.getSkuId());
                }
                int newQty = inv.getQty() + diff;
                if (newQty < 0) {
                    throw new BizException("调整后库存为负, skuId=" + item.getSkuId());
                }
                inv.setQty(newQty);
                inventoryMapper.updateById(inv);

                InventoryLog logEntry = new InventoryLog();
                logEntry.setOrgId(orgId);
                logEntry.setSkuId(item.getSkuId());
                logEntry.setBatchNo(item.getBatchNo());
                logEntry.setLocationId(item.getLocationId());
                logEntry.setOpType("ADJUST");
                logEntry.setQty(diff);
                logEntry.setBizNo(order.getStocktakeNo());
                logEntry.setRemark("盘点调整, 复核人=" + reviewer);
                logMapper.insert(logEntry);
            }
            order.setStatus(StateMachines.StocktakeStatus.FINISHED.name());
        } else {
            // 复核不通过退回盘点中
            order.setStatus(StateMachines.StocktakeStatus.COUNTING.name());
        }
        orderMapper.updateById(order);
    }
}
