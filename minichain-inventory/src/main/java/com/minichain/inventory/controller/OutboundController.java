package com.minichain.inventory.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.BizException;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.common.TenantContext;
import com.minichain.inventory.entity.OutboundOrder;
import com.minichain.inventory.entity.OutboundOrderItem;
import com.minichain.inventory.mapper.OutboundOrderMapper;
import com.minichain.inventory.mapper.OutboundOrderItemMapper;
import com.minichain.inventory.service.OutboundService;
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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 出库接口：创建出库单 / 扫码拣货（FEFO）/ 复核发货
 * <p>
 * 安全加固（对应审计 #9/#14）：
 * 1. 列表/按单号查询按当前用户 orgId 隔离；拣货/发货校验单据归属（防 IDOR）；
 * 2. 创建请求改用 DTO 白名单，orgId 从 token 取，禁止客户端注入。
 */
@RestController
@RequestMapping("/outbound")
@RequiredArgsConstructor
public class OutboundController {

    private final OutboundService outboundService;
    private final OutboundOrderMapper orderMapper;
    private final OutboundOrderItemMapper itemMapper;

    /**
     * 创建出库单，请求体：{ "order": {...}, "items": [...] }
     */
    @PostMapping("/create")
    public Result<OutboundOrder> create(@RequestBody CreateRequest body, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));

        OutboundOrder order = new OutboundOrder();
        if (body.getOrder() != null) {
            CreateRequest.OrderForm f = body.getOrder();
            order.setCustomerName(f.getCustomerName());
            order.setRemark(f.getRemark());
        }
        order.setOrgId(orgId);

        List<OutboundOrderItem> items = body.getItems() == null ? List.of()
                : body.getItems().stream().map(i -> {
                    OutboundOrderItem item = new OutboundOrderItem();
                    item.setSkuId(i.getSkuId());
                    item.setQty(i.getQty());
                    return item;
                }).toList();

        return Result.ok(outboundService.create(order, items));
    }

    /**
     * 扫码拣货（FEFO 批次分配 + 锁定库存）
     */
    @PostMapping("/{id}/pick")
    public Result<Void> pick(@PathVariable Long id, @RequestBody PickRequest req,
                             HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        checkOwnership(id, orgId);
        outboundService.scanPick(id, req.getSkuId(), req.getQty(), orgId);
        return Result.ok();
    }

    /**
     * 复核发货（扣减库存）
     */
    @PostMapping("/{id}/ship")
    public Result<Void> ship(@PathVariable Long id, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        checkOwnership(id, orgId);
        outboundService.ship(id, orgId);
        return Result.ok();
    }

    @GetMapping("/page")
    public Result<PageResult<OutboundOrder>> page(@RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "10") long size,
                                                  HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Page<OutboundOrder> p = orderMapper.selectPage(new Page<>(page, size),
                Wrappers.<OutboundOrder>lambdaQuery()
                        .eq(orgId != null, OutboundOrder::getOrgId, orgId)
                        .orderByDesc(OutboundOrder::getCreateTime));
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    /**
     * 按出库单号查询（PDA 扫码出库加载拣货明细），校验归属
     */
    @GetMapping("/{outboundNo}")
    public Result<Map<String, Object>> byNo(@PathVariable String outboundNo, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        OutboundOrder order = orderMapper.selectOne(Wrappers.<OutboundOrder>lambdaQuery()
                .eq(OutboundOrder::getOutboundNo, outboundNo)
                .eq(orgId != null, OutboundOrder::getOrgId, orgId));
        if (order == null) {
            return Result.ok(null);
        }
        List<Map<String, Object>> items = itemMapper.listPickItems(order.getId());
        Map<String, Object> data = new HashMap<>();
        data.put("id", order.getId());
        data.put("outboundNo", order.getOutboundNo());
        data.put("status", order.getStatus());
        data.put("customerName", order.getCustomerName());
        data.put("items", items);
        return Result.ok(data);
    }

    /**
     * 校验出库单归属：orgId 为 null（超管）放行，否则必须一致。
     */
    private void checkOwnership(Long id, Long orgId) {
        OutboundOrder order = orderMapper.selectById(id);
        if (order == null) {
            throw new BizException("出库单不存在");
        }
        if (orgId != null && !orgId.equals(order.getOrgId())) {
            throw new BizException(403, "无权操作其他组织的出库单");
        }
    }

    @Data
    public static class PickRequest {
        private Long skuId;
        private Integer qty;
    }

    @Data
    public static class CreateRequest {
        private OrderForm order;
        private List<ItemForm> items;

        @Data
        public static class OrderForm {
            private String customerName;
            private String remark;
        }

        @Data
        public static class ItemForm {
            private Long skuId;
            private Integer qty;
        }
    }
}
