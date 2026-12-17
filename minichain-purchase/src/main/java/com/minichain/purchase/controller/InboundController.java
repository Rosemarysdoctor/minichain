package com.minichain.purchase.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.common.BizException;
import com.minichain.common.Result;
import com.minichain.common.StateMachines;
import com.minichain.common.TenantContext;
import com.minichain.purchase.entity.InboundOrder;
import com.minichain.purchase.entity.InboundOrderItem;
import com.minichain.purchase.entity.PurchaseOrder;
import com.minichain.purchase.entity.PurchaseOrderItem;
import com.minichain.purchase.mapper.InboundOrderItemMapper;
import com.minichain.purchase.mapper.InboundOrderMapper;
import com.minichain.purchase.mapper.PurchaseOrderItemMapper;
import com.minichain.purchase.mapper.PurchaseOrderMapper;
import com.minichain.purchase.service.InventorySyncService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 商户端入库单管理：待收货列表 / 确认收货。
 * <p>
 * 供应商提交「入库申请」（关联采购单）后，商户在此确认收货；
 * 确认后入库单 FINISHED，关联采购单按到货情况推进到 PARTIAL_ARRIVED / COMPLETED，
 * 从而进入对账结算闭环（COMPLETED 即视为已结算）。
 */
@RestController
@RequestMapping("/inbound")
@RequiredArgsConstructor
public class InboundController {

    private final InboundOrderMapper inboundOrderMapper;
    private final InboundOrderItemMapper inboundItemMapper;
    private final PurchaseOrderMapper orderMapper;
    private final PurchaseOrderItemMapper itemMapper;
    private final InventorySyncService inventorySyncService;

    /**
     * 待收货入库单列表（按当前组织隔离）
     */
    @GetMapping("/pending")
    public Result<List<Map<String, Object>>> pending(HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        return Result.ok(inboundOrderMapper.listPendingByOrg(orgId));
    }

    /**
     * 确认收货：入库单 WAIT_RECEIVE -> FINISHED，并把关联采购单推进到货状态。
     */
    @PostMapping("/{id}/confirm")
    @Transactional
    public Result<Void> confirm(@PathVariable Long id, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));

        InboundOrder inbound = inboundOrderMapper.selectById(id);
        if (inbound == null) {
            throw new BizException("入库单不存在");
        }
        if (!StateMachines.InboundStatus.WAIT_RECEIVE.name().equals(inbound.getStatus())) {
            throw new BizException("该入库单已处理，请勿重复收货");
        }

        // 归属校验：入库单必须关联采购单，且采购单属于当前组织
        PurchaseOrder po = inbound.getPurchaseOrderId() == null
                ? null : orderMapper.selectById(inbound.getPurchaseOrderId());
        if (po == null) {
            throw new BizException("入库单未关联采购单，无法收货（请走采购单到货登记）");
        }
        if (orgId != null && !orgId.equals(po.getOrgId())) {
            throw new BizException(403, "无权操作其他组织的入库单");
        }

        // 入库单置为已入库
        inbound.setStatus(StateMachines.InboundStatus.FINISHED.name());
        inboundOrderMapper.updateById(inbound);

        // 将入库单明细的到货数量累加到采购单明细 arrivedQty（供应商入库申请时不写，此处补记）
        accumulateArrived(inbound.getId(), po.getId());

        // 真正入库：写库存表 + 流水（否则库存查询/流水/大屏/仓库都看不到）
        syncInventoryToStock(inbound, po);

        // 关联采购单推进到货状态：全部明细到货则 COMPLETED，否则 PARTIAL_ARRIVED
        advancePurchaseOrder(po);
        return Result.ok();
    }

    /**
     * 把入库单明细的到货数量真正写入 inventory 库存表 + inventory_log 流水。
     */
    private void syncInventoryToStock(InboundOrder inbound, PurchaseOrder po) {
        List<InboundOrderItem> inboundItems = inboundItemMapper.selectList(
                Wrappers.<InboundOrderItem>lambdaQuery()
                        .eq(InboundOrderItem::getInboundOrderId, inbound.getId()));
        if (inboundItems.isEmpty()) {
            return;
        }
        for (InboundOrderItem ii : inboundItems) {
            int qty = ii.getQty() == null ? 0 : ii.getQty();
            if (qty <= 0 || ii.getSkuId() == null) {
                continue;
            }
            // 入库单明细无批次号，按 SKU 聚合入库（批次留空）
            inventorySyncService.inbound(po.getOrgId(), ii.getSkuId(), null, qty,
                    inbound.getInboundNo(), "采购收货入库");
        }
    }

    /**
     * 按入库单明细，把到货数量累加到采购单明细的 arrivedQty。
     * 同一 SKU 有多条入库明细时累加处理。
     */
    private void accumulateArrived(Long inboundOrderId, Long purchaseOrderId) {
        List<InboundOrderItem> inboundItems = inboundItemMapper.selectList(
                Wrappers.<InboundOrderItem>lambdaQuery()
                        .eq(InboundOrderItem::getInboundOrderId, inboundOrderId));
        if (inboundItems.isEmpty()) {
            return;
        }
        List<PurchaseOrderItem> poItems = itemMapper.selectList(
                Wrappers.<PurchaseOrderItem>lambdaQuery()
                        .eq(PurchaseOrderItem::getOrderId, purchaseOrderId));
        for (InboundOrderItem ii : inboundItems) {
            int qty = ii.getQty() == null ? 0 : ii.getQty();
            if (qty <= 0) {
                continue;
            }
            for (PurchaseOrderItem pi : poItems) {
                if (pi.getSkuId() != null && pi.getSkuId().equals(ii.getSkuId())) {
                    int arrived = pi.getArrivedQty() == null ? 0 : pi.getArrivedQty();
                    pi.setArrivedQty(arrived + qty);
                    itemMapper.updateById(pi);
                    break;
                }
            }
        }
    }

    private void advancePurchaseOrder(PurchaseOrder po) {
        StateMachines.PurchaseStatus current =
                StateMachines.PurchaseStatus.valueOf(po.getStatus());
        if (current == StateMachines.PurchaseStatus.COMPLETED) {
            return;
        }
        List<PurchaseOrderItem> items = itemMapper.selectList(
                Wrappers.<PurchaseOrderItem>lambdaQuery()
                        .eq(PurchaseOrderItem::getOrderId, po.getId()));
        boolean allArrived = items.stream()
                .allMatch(i -> i.getArrivedQty() != null && i.getArrivedQty() >= i.getQty());
        StateMachines.PurchaseStatus target = allArrived
                ? StateMachines.PurchaseStatus.COMPLETED
                : StateMachines.PurchaseStatus.PARTIAL_ARRIVED;
        // 仅当目标状态是合法流转时才推进（避免非法流转抛异常中断收货）
        try {
            StateMachines.checkPurchaseTransition(current, target);
        } catch (BizException e) {
            return;
        }
        po.setStatus(target.name());
        orderMapper.updateById(po);
    }
}
