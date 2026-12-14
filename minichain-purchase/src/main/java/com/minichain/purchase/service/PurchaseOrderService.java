package com.minichain.purchase.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minichain.common.BizException;
import com.minichain.common.StateMachines;
import com.minichain.purchase.entity.InboundOrder;
import com.minichain.purchase.entity.InboundOrderItem;
import com.minichain.purchase.entity.LocalMessage;
import com.minichain.purchase.entity.PurchaseOrder;
import com.minichain.purchase.entity.PurchaseOrderItem;
import com.minichain.purchase.mapper.InboundOrderItemMapper;
import com.minichain.purchase.mapper.InboundOrderMapper;
import com.minichain.purchase.mapper.PurchaseOrderItemMapper;
import com.minichain.purchase.mapper.PurchaseOrderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 采购单服务：状态机流转 + 到货生成入库单 + 本地消息防丢单
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PurchaseOrderService {

    private static final DateTimeFormatter NO_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final PurchaseOrderMapper orderMapper;
    private final PurchaseOrderItemMapper itemMapper;
    private final InboundOrderMapper inboundOrderMapper;
    private final InboundOrderItemMapper inboundItemMapper;
    private final LocalMessageService localMessageService;
    private final FlowableApprovalService flowableApprovalService;
    private final ObjectMapper objectMapper;

    /**
     * 创建采购单（DRAFT）。
     * orgId 为 null 表示平台超管创建；否则强制归属当前组织。
     */
    @Transactional
    public PurchaseOrder create(PurchaseOrder order, List<PurchaseOrderItem> items, Long orgId) {
        order.setId(null);
        order.setOrderNo("PO" + LocalDateTime.now().format(NO_FMT)
                + ThreadLocalRandom.current().nextInt(100, 999));
        order.setStatus(StateMachines.PurchaseStatus.DRAFT.name());
        // 强制归属当前组织，防止客户端注入他人 orgId
        order.setOrgId(orgId);
        order.setCreatorId(null);
        order.setApproverId(null);
        BigDecimal total = items == null ? BigDecimal.ZERO : items.stream()
                .map(i -> i.getPrice().multiply(BigDecimal.valueOf(i.getQty())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        order.setTotalAmount(total);
        orderMapper.insert(order);

        if (items != null) {
            for (PurchaseOrderItem item : items) {
                item.setId(null);
                item.setOrderId(order.getId());
                item.setArrivedQty(0);
                itemMapper.insert(item);
            }
        }
        return order;
    }

    /**
     * 提交审批：DRAFT -> PENDING_APPROVAL（状态机校验），记录提交人。
     */
    @Transactional
    public void submit(Long orderId, Long orgId, Long userId) {
        PurchaseOrder order = mustGetOwned(orderId, orgId);
        StateMachines.checkPurchaseTransition(
                StateMachines.PurchaseStatus.valueOf(order.getStatus()),
                StateMachines.PurchaseStatus.PENDING_APPROVAL);
        order.setStatus(StateMachines.PurchaseStatus.PENDING_APPROVAL.name());
        order.setCreatorId(userId);
        orderMapper.updateById(order);
    }

    /**
     * 审批通过：PENDING_APPROVAL -> APPROVED
     * 职责分离：审批人不得与提交人相同（自提自批），审批人从 token 取而非 body。
     */
    @Transactional
    public void approve(Long orderId, Long orgId, Long userId) {
        PurchaseOrder order = mustGetOwned(orderId, orgId);
        StateMachines.checkPurchaseTransition(
                StateMachines.PurchaseStatus.valueOf(order.getStatus()),
                StateMachines.PurchaseStatus.APPROVED);
        if (order.getCreatorId() != null && order.getCreatorId().equals(userId)) {
            throw new BizException("提交人与审批人不能为同一人（职责分离）");
        }
        // 预留 Flowable 审批流（骨架直接返回通过）
        boolean approved = flowableApprovalService.startApproval(orderId);
        if (!approved) {
            throw new BizException("审批未通过");
        }
        order.setStatus(StateMachines.PurchaseStatus.APPROVED.name());
        order.setApproverId(userId);
        orderMapper.updateById(order);
    }

    /**
     * 下单：APPROVED -> ORDERED
     * 写本地消息（与业务同事务），并发送 MQ；发送失败由补偿任务兜底。
     */
    @Transactional
    public void placeOrder(Long orderId, Long orgId) {
        PurchaseOrder order = mustGetOwned(orderId, orgId);
        StateMachines.checkPurchaseTransition(
                StateMachines.PurchaseStatus.valueOf(order.getStatus()),
                StateMachines.PurchaseStatus.ORDERED);
        order.setStatus(StateMachines.PurchaseStatus.ORDERED.name());
        orderMapper.updateById(order);

        // ===== 本地消息表：与状态变更同一事务写入，保证不丢单 =====
        LocalMessage msg = localMessageService.saveInit(
                "PURCHASE_ORDERED", orderId,
                Map.of("orderId", orderId, "orderNo", order.getOrderNo(),
                        "supplierId", order.getSupplierId()));
        // 先落库后发送；发送失败不回滚，由 LocalMessageCompensation 定时重发
        localMessageService.send(msg, com.minichain.purchase.config.RabbitConfig.ROUTING_PURCHASE_ORDERED);
    }

    /**
     * 到货登记：ORDERED/PARTIAL_ARRIVED -> PARTIAL_ARRIVED / COMPLETED
     * 按明细 arrivedQty 与 qty 比较判断，并生成入库单推给库存服务。
     */
    @Transactional
    public InboundOrder arrive(Long orderId, Map<Long, Integer> arrivedMap, Long orgId) {
        PurchaseOrder order = mustGetOwned(orderId, orgId);

        List<PurchaseOrderItem> items = itemMapper.selectList(
                Wrappers.<PurchaseOrderItem>lambdaQuery().eq(PurchaseOrderItem::getOrderId, orderId));
        boolean allArrived = true;
        for (PurchaseOrderItem item : items) {
            int arrived = arrivedMap.getOrDefault(item.getSkuId(), 0);
            if (arrived > 0) {
                item.setArrivedQty(item.getArrivedQty() + arrived);
                itemMapper.updateById(item);
            }
            if (item.getArrivedQty() < item.getQty()) {
                allArrived = false;
            }
        }

        // 状态流转：部分到货 / 全部完成（状态机校验单一目标状态）
        StateMachines.PurchaseStatus target = allArrived
                ? StateMachines.PurchaseStatus.COMPLETED
                : StateMachines.PurchaseStatus.PARTIAL_ARRIVED;
        StateMachines.checkPurchaseTransition(
                StateMachines.PurchaseStatus.valueOf(order.getStatus()), target);
        order.setStatus(target.name());
        orderMapper.updateById(order);

        // 生成入库单（库存服务扫码上架）
        return createInboundOrder(order, items, arrivedMap);
    }

    private InboundOrder createInboundOrder(PurchaseOrder order,
                                            List<PurchaseOrderItem> items,
                                            Map<Long, Integer> arrivedMap) {
        InboundOrder inbound = new InboundOrder();
        inbound.setInboundNo("IN" + LocalDateTime.now().format(NO_FMT)
                + ThreadLocalRandom.current().nextInt(100, 999));
        inbound.setPurchaseOrderId(order.getId());
        inbound.setSupplierId(order.getSupplierId());
        inbound.setStatus(StateMachines.InboundStatus.WAIT_RECEIVE.name());
        inbound.setRemark("由采购单 " + order.getOrderNo() + " 到货生成");
        inboundOrderMapper.insert(inbound);

        for (PurchaseOrderItem item : items) {
            int arrived = arrivedMap.getOrDefault(item.getSkuId(), 0);
            if (arrived <= 0) {
                continue;
            }
            InboundOrderItem inboundItem = new InboundOrderItem();
            inboundItem.setInboundOrderId(inbound.getId());
            inboundItem.setSkuId(item.getSkuId());
            inboundItem.setQty(arrived);
            inboundItem.setReceivedQty(0);
            inboundItemMapper.insert(inboundItem);
        }
        return inbound;
    }

    /**
     * 取消采购单：DRAFT/APPROVED 直接取消；PENDING_APPROVAL 退回草稿后取消
     */
    @Transactional
    public void cancel(Long orderId, Long orgId) {
        PurchaseOrder order = mustGetOwned(orderId, orgId);
        StateMachines.PurchaseStatus status = StateMachines.PurchaseStatus.valueOf(order.getStatus());
        if (status == StateMachines.PurchaseStatus.PENDING_APPROVAL) {
            // 状态机无 PENDING_APPROVAL->CANCELLED 直接路径，先退回草稿
            order.setStatus(StateMachines.PurchaseStatus.DRAFT.name());
            orderMapper.updateById(order);
            status = StateMachines.PurchaseStatus.DRAFT;
        }
        StateMachines.checkPurchaseTransition(status, StateMachines.PurchaseStatus.CANCELLED);
        order.setStatus(StateMachines.PurchaseStatus.CANCELLED.name());
        orderMapper.updateById(order);
    }

    private PurchaseOrder mustGet(Long id) {
        PurchaseOrder order = orderMapper.selectById(id);
        if (order == null) {
            throw new BizException("采购单不存在: " + id);
        }
        return order;
    }

    /**
     * 取单并校验归属（对应安全审计 #6 IDOR 修复）。
     * orgId 为 null 表示平台超管，可操作全部；否则单据 orgId 必须与当前 orgId 一致。
     */
    private PurchaseOrder mustGetOwned(Long id, Long orgId) {
        PurchaseOrder order = mustGet(id);
        if (orgId != null && !orgId.equals(order.getOrgId())) {
            throw new BizException(403, "无权操作其他组织的采购单");
        }
        return order;
    }
}
