package com.minichain.purchase.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.BizException;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.common.TenantContext;
import com.minichain.purchase.entity.InboundOrder;
import com.minichain.purchase.entity.PurchaseOrder;
import com.minichain.purchase.entity.PurchaseOrderItem;
import com.minichain.purchase.mapper.InboundOrderMapper;
import com.minichain.purchase.mapper.PurchaseOrderItemMapper;
import com.minichain.purchase.mapper.PurchaseOrderMapper;
import com.minichain.purchase.service.PurchaseOrderService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 采购单接口：创建/提交/审批/下单/到货
 * <p>
 * 安全加固（对应审计 #6/#7/#14）：
 * 1. 所有单据操作从 token 提取 orgId/userId 传给 service 做归属校验（防 IDOR）；
 * 2. 创建请求改用专用 DTO 白名单赋值，禁止客户端注入 orgId/status 等敏感字段；
 * 3. 审批人身份从 token 取，不再信任请求体；提交人 ≠ 审批人（职责分离）。
 */
@RestController
@RequestMapping("/order")
@RequiredArgsConstructor
public class PurchaseOrderController {

    private final PurchaseOrderService orderService;
    private final PurchaseOrderMapper orderMapper;
    private final PurchaseOrderItemMapper itemMapper;
    private final InboundOrderMapper inboundOrderMapper;

    /**
     * 草稿创建
     * 请求体：{ "order": {...}, "items": [...] }
     */
    @PostMapping("/create")
    public Result<PurchaseOrder> create(@RequestBody CreateRequest body, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));

        PurchaseOrder order = new PurchaseOrder();
        if (body.getOrder() != null) {
            CreateRequest.OrderForm f = body.getOrder();
            order.setSupplierId(f.getSupplierId());
            order.setCompanion(f.getCompanion());
            order.setRemark(f.getRemark());
        }
        // orgId 由 token 决定，客户端无法注入
        order.setOrgId(orgId);

        List<PurchaseOrderItem> items = body.getItems() == null ? List.of()
                : body.getItems().stream().map(i -> {
                    PurchaseOrderItem item = new PurchaseOrderItem();
                    item.setSkuId(i.getSkuId());
                    item.setQty(i.getQty());
                    item.setPrice(i.getPrice());
                    return item;
                }).toList();

        return Result.ok(orderService.create(order, items, orgId));
    }

    @PostMapping("/{id}/submit")
    public Result<Void> submit(@PathVariable Long id, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Long userId = TenantContext.getUserId(request.getHeader("Authorization"));
        orderService.submit(id, orgId, userId);
        return Result.ok();
    }

    @PostMapping("/{id}/approve")
    public Result<Void> approve(@PathVariable Long id, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Long userId = TenantContext.getUserId(request.getHeader("Authorization"));
        orderService.approve(id, orgId, userId);
        return Result.ok();
    }

    @PostMapping("/{id}/place-order")
    public Result<Void> placeOrder(@PathVariable Long id, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        orderService.placeOrder(id, orgId);
        return Result.ok();
    }

    /**
     * 到货登记，请求体：{ "skuId": arrivedQty, ... }
     */
    @SuppressWarnings("unchecked")
    @PostMapping("/{id}/arrive")
    public Result<InboundOrder> arrive(@PathVariable Long id, @RequestBody Map<String, Integer> arrivedMap,
                                       HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        return Result.ok(orderService.arrive(id, (Map<Long, Integer>) (Map) arrivedMap, orgId));
    }

    /**
     * 取消采购单（仅草稿/待审批/已审批可取消）
     */
    @PostMapping("/{id}/cancel")
    public Result<Void> cancel(@PathVariable Long id, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        orderService.cancel(id, orgId);
        return Result.ok();
    }

    @GetMapping("/page")
    public Result<PageResult<PurchaseOrder>> page(@RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "10") long size,
                                                  @RequestParam(required = false) String orderNo,
                                                  @RequestParam(required = false) String status,
                                                  HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Page<PurchaseOrder> p = orderMapper.selectPage(new Page<>(page, size),
                Wrappers.<PurchaseOrder>lambdaQuery()
                        .eq(orgId != null, PurchaseOrder::getOrgId, orgId)
                        .like(orderNo != null && !orderNo.isBlank(), PurchaseOrder::getOrderNo, orderNo)
                        .eq(status != null && !status.isBlank(), PurchaseOrder::getStatus, status)
                        .orderByDesc(PurchaseOrder::getCreateTime));
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        PurchaseOrder order = orderMapper.selectById(id);
        if (order == null) {
            throw new BizException("采购单不存在");
        }
        if (orgId != null && !orgId.equals(order.getOrgId())) {
            throw new BizException(403, "无权查看其他组织的采购单");
        }
        List<Map<String, Object>> items = itemMapper.selectItemView(id);
        return Result.ok(Map.of("order", order, "items", items));
    }

    @GetMapping("/inbound/page")
    public Result<PageResult<InboundOrder>> inboundPage(@RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "10") long size) {
        Page<InboundOrder> p = inboundOrderMapper.selectPage(new Page<>(page, size),
                Wrappers.<InboundOrder>lambdaQuery().orderByDesc(InboundOrder::getCreateTime));
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    /**
     * 创建请求 DTO（字段白名单，防敏感字段注入）
     */
    @Data
    public static class CreateRequest {
        private OrderForm order;
        private List<ItemForm> items;

        @Data
        public static class OrderForm {
            private Long supplierId;
            private String companion;
            private String remark;
        }

        @Data
        public static class ItemForm {
            private Long skuId;
            private Integer qty;
            private BigDecimal price;
        }
    }
}
