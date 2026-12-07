package com.minichain.purchase.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 采购单接口：创建/提交/审批/下单/到货
 * <p>
 * TODO 敏感操作（approve/placeOrder）应加 @RequiresPermission（需依赖 minichain-user 模块）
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
    public Result<PurchaseOrder> create(@RequestBody Map<String, Object> body) {
        PurchaseOrder order = new com.fasterxml.jackson.databind.ObjectMapper().convertValue(
                body.get("order"), PurchaseOrder.class);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemMaps = (List<Map<String, Object>>) body.get("items");
        List<PurchaseOrderItem> items = itemMaps == null ? List.of() : itemMaps.stream()
                .map(m -> new com.fasterxml.jackson.databind.ObjectMapper().convertValue(m, PurchaseOrderItem.class))
                .toList();
        return Result.ok(orderService.create(order, items));
    }

    @PostMapping("/{id}/submit")
    public Result<Void> submit(@PathVariable Long id) {
        orderService.submit(id);
        return Result.ok();
    }

    @PostMapping("/{id}/approve")
    public Result<Void> approve(@PathVariable Long id) {
        orderService.approve(id);
        return Result.ok();
    }

    @PostMapping("/{id}/place-order")
    public Result<Void> placeOrder(@PathVariable Long id) {
        orderService.placeOrder(id);
        return Result.ok();
    }

    /**
     * 到货登记，请求体：{ "skuId": arrivedQty, ... }
     */
    @SuppressWarnings("unchecked")
    @PostMapping("/{id}/arrive")
    public Result<InboundOrder> arrive(@PathVariable Long id, @RequestBody Map<String, Integer> arrivedMap) {
        return Result.ok(orderService.arrive(id, (Map<Long, Integer>) (Map) arrivedMap));
    }

    /**
     * 取消采购单（仅草稿/待审批/已审批可取消）
     */
    @PostMapping("/{id}/cancel")
    public Result<Void> cancel(@PathVariable Long id) {
        orderService.cancel(id);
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
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        PurchaseOrder order = orderMapper.selectById(id);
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
}
