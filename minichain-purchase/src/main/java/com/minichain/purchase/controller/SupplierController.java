package com.minichain.purchase.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.common.BizException;
import com.minichain.common.Result;
import com.minichain.common.StateMachines;
import com.minichain.common.TenantContext;
import com.minichain.purchase.entity.InboundOrder;
import com.minichain.purchase.entity.InboundOrderItem;
import com.minichain.purchase.entity.PurchaseOrder;
import com.minichain.purchase.entity.Supplier;
import com.minichain.purchase.mapper.InboundOrderItemMapper;
import com.minichain.purchase.mapper.InboundOrderMapper;
import com.minichain.purchase.mapper.OrgSupplierMapper;
import com.minichain.purchase.mapper.PurchaseOrderItemMapper;
import com.minichain.purchase.mapper.PurchaseOrderMapper;
import com.minichain.purchase.mapper.SupplierMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 供应商端接口：供应商列表 / 入库申请 / 对账单 / 我的待送货采购单
 * <p>
 * 入库申请支持关联采购单：供应商选择「商户已下单给自己」的采购单，入库即落到该采购单名下，
 * 商户收货确认后采购单流转到 COMPLETED，从而进入对账结算闭环。
 */
@RestController
@RequestMapping
@RequiredArgsConstructor
public class SupplierController {

    private final PurchaseOrderMapper orderMapper;
    private final PurchaseOrderItemMapper orderItemMapper;
    private final InboundOrderMapper inboundOrderMapper;
    private final InboundOrderItemMapper inboundItemMapper;
    private final SupplierMapper supplierMapper;
    private final OrgSupplierMapper orgSupplierMapper;

    /**
     * 供应商列表（供采购单下拉框）：从 supplier 主数据表读取
     */
    @GetMapping("/supplier/list")
    public Result<List<Supplier>> supplierList() {
        return Result.ok(supplierMapper.selectList(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<Supplier>lambdaQuery()
                        .eq(Supplier::getStatus, 1)
                        .orderByDesc(Supplier::getCreateTime)));
    }

    /**
     * 供应商可见的「已下单待送货」采购单列表（供入库申请下拉选择）。
     * <p>
     * 只返回「当前供应商」名下、状态为 ORDERED / PARTIAL_ARRIVED 的采购单
     * （即商户已下单、货还没到齐的单据）。
     */
    @GetMapping("/supplier/orders")
    public Result<List<PurchaseOrder>> myOrders(HttpServletRequest request) {
        Long supplierId = TenantContext.getSupplierId(request.getHeader("Authorization"));
        if (supplierId == null) {
            throw new BizException(403, "仅供应商账号可查看");
        }
        List<PurchaseOrder> orders = orderMapper.selectList(
                Wrappers.<PurchaseOrder>lambdaQuery()
                        .eq(PurchaseOrder::getSupplierId, supplierId)
                        .in(PurchaseOrder::getStatus,
                                StateMachines.PurchaseStatus.ORDERED.name(),
                                StateMachines.PurchaseStatus.PARTIAL_ARRIVED.name())
                        .orderByDesc(PurchaseOrder::getCreateTime));
        // 填充明细（含 SKU 名称/编码 + 剩余可入库数量），供前端自动带出
        for (PurchaseOrder po : orders) {
            List<Map<String, Object>> items = orderItemMapper.selectItemView(po.getId());
            for (Map<String, Object> item : items) {
                Object qty = item.get("qty");
                Object arrivedQty = item.get("arrivedQty");
                int q = qty == null ? 0 : ((Number) qty).intValue();
                int a = arrivedQty == null ? 0 : ((Number) arrivedQty).intValue();
                item.put("remainingQty", Math.max(0, q - a));
            }
            po.setItems(items);
        }
        return Result.ok(orders);
    }

    /**
     * 供应商入库申请：登记待收货的入库单
     * <p>
     * supplierId 从 token 解析（当前供应商身份），避免前端伪造；
     * 可选携带 purchaseOrderId 关联采购单，携带时校验归属与状态。
     */
    @PostMapping("/inbound-apply")
    public Result<InboundOrder> inboundApply(@RequestBody Map<String, Object> body,
                                             HttpServletRequest request) {
        Long supplierId = TenantContext.getSupplierId(request.getHeader("Authorization"));
        if (supplierId == null) {
            throw new BizException(403, "仅供应商账号可提交入库申请");
        }

        InboundOrder inbound = new InboundOrder();
        inbound.setInboundNo("IN" + LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(100, 999));
        inbound.setSupplierId(supplierId);
        inbound.setStatus(StateMachines.InboundStatus.WAIT_RECEIVE.name());
        inbound.setRemark(body.get("remark") == null ? null : body.get("remark").toString());

        // 关联采购单（可选）：校验该采购单属于当前供应商、且处于待收货状态
        Object poId = body.get("purchaseOrderId");
        if (poId != null && !poId.toString().isBlank()) {
            Long purchaseOrderId = Long.valueOf(poId.toString());
            PurchaseOrder po = orderMapper.selectById(purchaseOrderId);
            if (po == null) {
                throw new BizException("关联采购单不存在");
            }
            if (!supplierId.equals(po.getSupplierId())) {
                throw new BizException(403, "无权为该采购单提交入库");
            }
            if (!StateMachines.PurchaseStatus.ORDERED.name().equals(po.getStatus())
                    && !StateMachines.PurchaseStatus.PARTIAL_ARRIVED.name().equals(po.getStatus())) {
                throw new BizException("该采购单当前状态不可入库（仅已下单/部分到货可入库）");
            }
            inbound.setPurchaseOrderId(purchaseOrderId);
        }

        inboundOrderMapper.insert(inbound);

        // 入库明细（可选，从 body 的 items 读取）
        Object itemsObj = body.get("items");
        if (itemsObj instanceof List<?> items) {
            for (Object o : items) {
                if (!(o instanceof Map<?, ?> m)) {
                    continue;
                }
                Long skuId = m.get("skuId") == null ? null : Long.valueOf(m.get("skuId").toString());
                Integer qty = m.get("qty") == null ? null : Integer.valueOf(m.get("qty").toString());
                if (skuId == null || qty == null || qty <= 0) {
                    continue;
                }
                InboundOrderItem item = new InboundOrderItem();
                item.setInboundOrderId(inbound.getId());
                item.setSkuId(skuId);
                item.setQty(qty);
                item.setReceivedQty(0);
                inboundItemMapper.insert(item);
            }
        }
        return Result.ok(inbound);
    }

    /**
     * 供应商对账单（按采购单聚合金额）
     * <p>
     * 只统计「当前供应商 + 已绑定老板」名下的采购单金额。
     * settled 依据：该供应商名下采购单是否全部为 COMPLETED（已完成=已结算）。
     */
    @GetMapping("/statement/page")
    public Result<Map<String, Object>> statementPage(@RequestParam(required = false) String beginDate,
                                                     @RequestParam(required = false) String endDate,
                                                     HttpServletRequest request) {
        String b = beginDate == null ? "" : beginDate;
        String e = endDate == null ? "" : endDate;
        Long supplierId = TenantContext.getSupplierId(request.getHeader("Authorization"));
        Map<String, Object> summary = orderMapper.statementSummaryBySupplier(b, e, supplierId);

        long orderCount = summary.get("orderCount") == null ? 0
                : ((Number) summary.get("orderCount")).longValue();
        long completedCount = orderMapper.countCompletedBySupplier(b, e, supplierId);
        boolean settled = orderCount > 0 && completedCount >= orderCount;

        Map<String, Object> row = new java.util.HashMap<>();
        row.put("statementNo", "STMT-" + b.replace("-", "") + "-" + e.replace("-", ""));
        row.put("period", (b.isEmpty() ? "起始" : b) + " ~ " + (e.isEmpty() ? "至今" : e));
        row.put("orderCount", orderCount);
        row.put("totalAmount", summary.getOrDefault("totalAmount", 0));
        row.put("settledAmount", summary.getOrDefault("settledAmount", 0));
        row.put("settled", settled);
        row.put("createdAt", LocalDateTime.now().toString());
        return Result.ok(Map.of(
                "total", 1,
                "list", List.of(row),
                "summary", Map.of(
                        "totalAmount", summary.getOrDefault("totalAmount", 0),
                        "settledAmount", summary.getOrDefault("settledAmount", 0),
                        "settled", settled)));
    }
}
