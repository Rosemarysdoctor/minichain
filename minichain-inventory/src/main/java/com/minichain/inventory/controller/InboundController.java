package com.minichain.inventory.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.BizException;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.common.TenantContext;
import com.minichain.inventory.entity.InboundReceipt;
import com.minichain.inventory.mapper.InboundReceiptMapper;
import com.minichain.inventory.service.InboundService;
import jakarta.servlet.http.HttpServletRequest;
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
 * <p>
 * 安全加固（对应审计 #9）：列表按 orgId 隔离；扫码入库校验收货单归属，防跨组织入库。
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
    public Result<InboundReceipt> scan(@RequestBody ScanInboundRequest req, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        // 校验收货单归属，防止操作他组织单据
        InboundReceipt receipt = receiptMapper.selectById(req.getReceiptId());
        if (receipt == null) {
            throw new BizException("收货单不存在");
        }
        if (orgId != null && !orgId.equals(receipt.getOrgId())) {
            throw new BizException(403, "无权操作其他组织的收货单");
        }
        return Result.ok(inboundService.scanInbound(req.getReceiptId(), req.getSkuId(),
                req.getBatchNo(), req.getExpiryDate(), req.getQty(), orgId));
    }

    /**
     * 直接入库（无需收货单）：PDA 扫码商品 + 指定/推荐库位后上架
     * 请求体：{ "skuId": ..., "batchNo": ..., "locationCode": ..., "quantity": ... }
     */
    @PostMapping
    public Result<Void> directInbound(@RequestBody DirectInboundRequest req, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        inboundService.directInbound(req.getSkuId(), req.getBatchNo(),
                req.getLocationCode(), req.getQuantity() == null ? 1 : req.getQuantity(), orgId);
        return Result.ok();
    }

    @GetMapping("/page")
    public Result<PageResult<InboundReceipt>> page(@RequestParam(defaultValue = "1") long page,
                                                   @RequestParam(defaultValue = "10") long size,
                                                   HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Page<InboundReceipt> p = receiptMapper.selectPage(new Page<>(page, size),
                Wrappers.<InboundReceipt>lambdaQuery()
                        .eq(orgId != null, InboundReceipt::getOrgId, orgId)
                        .orderByDesc(InboundReceipt::getCreateTime));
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
