package com.minichain.inventory.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.inventory.entity.InboundReceipt;
import com.minichain.inventory.mapper.InboundReceiptMapper;
import com.minichain.inventory.service.InboundService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 入库接口：收货单查询 + 扫码入库
 */
@RestController
@RequestMapping("/inbound")
@RequiredArgsConstructor
public class InboundController {

    private final InboundService inboundService;
    private final InboundReceiptMapper receiptMapper;

    /**
     * 扫码入库（收货 + 智能库位上架）
     */
    @PostMapping("/scan")
    public Result<InboundReceipt> scan(@RequestBody ScanInboundRequest req) {
        return Result.ok(inboundService.scanInbound(req.getReceiptId(), req.getSkuId(),
                req.getBatchNo(), req.getExpiryDate(), req.getQty()));
    }

    /**
     * 直接入库（无需收货单）：PDA 扫码商品 + 指定/推荐库位后上架
     * 请求体：{ "skuId": ..., "batchNo": ..., "locationCode": ..., "quantity": ... }
     */
    @PostMapping
    public Result<Void> directInbound(@RequestBody DirectInboundRequest req) {
        inboundService.directInbound(req.getSkuId(), req.getBatchNo(),
                req.getLocationCode(), req.getQuantity() == null ? 1 : req.getQuantity());
        return Result.ok();
    }

    @GetMapping("/page")
    public Result<PageResult<InboundReceipt>> page(@RequestParam(defaultValue = "1") long page,
                                                   @RequestParam(defaultValue = "10") long size) {
        Page<InboundReceipt> p = receiptMapper.selectPage(new Page<>(page, size),
                Wrappers.<InboundReceipt>lambdaQuery().orderByDesc(InboundReceipt::getCreateTime));
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    /**
     * 扫码入库请求体
     */
    @Data
    public static class ScanInboundRequest {
        private Long receiptId;
        private Long skuId;
        private String batchNo;
        private LocalDate expiryDate;
        private Integer qty;
    }

    /**
     * 直接入库请求体
     */
    @Data
    public static class DirectInboundRequest {
        private Long skuId;
        private String batchNo;
        private String locationCode;
        private Integer quantity;
    }
}
