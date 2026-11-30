package com.minichain.inventory.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.inventory.entity.OutboundOrder;
import com.minichain.inventory.entity.OutboundOrderItem;
import com.minichain.inventory.mapper.OutboundOrderMapper;
import com.minichain.inventory.service.OutboundService;
import lombok.Data;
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
 * 出库接口：创建出库单 / 扫码拣货（FEFO）/ 复核发货
 */
@RestController
@RequestMapping("/outbound")
@RequiredArgsConstructor
public class OutboundController {

    private final OutboundService outboundService;
    private final OutboundOrderMapper orderMapper;

    /**
     * 创建出库单，请求体：{ "order": {...}, "items": [...] }
     */
    @PostMapping("/create")
    public Result<OutboundOrder> create(@RequestBody Map<String, Object> body) {
        OutboundOrder order = new com.fasterxml.jackson.databind.ObjectMapper().convertValue(
                body.get("order"), OutboundOrder.class);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemMaps = (List<Map<String, Object>>) body.get("items");
        List<OutboundOrderItem> items = itemMaps == null ? List.of() : itemMaps.stream()
                .map(m -> new com.fasterxml.jackson.databind.ObjectMapper().convertValue(m, OutboundOrderItem.class))
                .toList();
        return Result.ok(outboundService.create(order, items));
    }

    /**
     * 扫码拣货（FEFO 批次分配 + 锁定库存）
     */
    @PostMapping("/{id}/pick")
    public Result<Void> pick(@PathVariable Long id, @RequestBody PickRequest req) {
        outboundService.scanPick(id, req.getSkuId(), req.getQty());
        return Result.ok();
    }

    /**
     * 复核发货（扣减库存）
     */
    @PostMapping("/{id}/ship")
    public Result<Void> ship(@PathVariable Long id) {
        outboundService.ship(id);
        return Result.ok();
    }

    @GetMapping("/page")
    public Result<PageResult<OutboundOrder>> page(@RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "10") long size) {
        Page<OutboundOrder> p = orderMapper.selectPage(new Page<>(page, size),
                Wrappers.<OutboundOrder>lambdaQuery().orderByDesc(OutboundOrder::getCreateTime));
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    @Data
    public static class PickRequest {
        private Long skuId;
        private Integer qty;
    }
}
