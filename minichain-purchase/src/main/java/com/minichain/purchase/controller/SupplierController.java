package com.minichain.purchase.controller;

import com.minichain.common.Result;
import com.minichain.common.StateMachines;
import com.minichain.common.TenantContext;
import com.minichain.purchase.entity.InboundOrder;
import com.minichain.purchase.entity.Supplier;
import com.minichain.purchase.mapper.InboundOrderMapper;
import com.minichain.purchase.mapper.OrgSupplierMapper;
import com.minichain.purchase.mapper.PurchaseOrderMapper;
import com.minichain.purchase.mapper.SupplierMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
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
 * 供应商端接口：供应商列表 / 入库申请 / 对账单
 */
@RestController
@RequestMapping
@RequiredArgsConstructor
public class SupplierController {

    private final PurchaseOrderMapper orderMapper;
    private final InboundOrderMapper inboundOrderMapper;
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
     * 供应商入库申请：登记待收货的入库单
     * <p>
     * 供应商登录后提交，supplierId 从 token 解析（当前供应商身份），
     * 避免前端伪造 supplierId。
     */
    @PostMapping("/inbound-apply")
    public Result<InboundOrder> inboundApply(@RequestBody Map<String, Object> body,
                                             HttpServletRequest request) {
        Long supplierId = TenantContext.getSupplierId(request.getHeader("Authorization"));
        InboundOrder inbound = new InboundOrder();
        inbound.setInboundNo("IN" + LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(100, 999));
        inbound.setSupplierId(supplierId);
        inbound.setStatus(StateMachines.InboundStatus.WAIT_RECEIVE.name());
        inbound.setRemark(body.get("remark") == null ? null : body.get("remark").toString());
        inboundOrderMapper.insert(inbound);
        return Result.ok(inbound);
    }

    /**
     * 供应商对账单（按采购单聚合金额）
     * <p>
     * 只统计「当前供应商 + 已绑定老板」名下的采购单金额。
     */
    @GetMapping("/statement/page")
    public Result<Map<String, Object>> statementPage(@RequestParam(required = false) String beginDate,
                                                     @RequestParam(required = false) String endDate,
                                                     HttpServletRequest request) {
        String b = beginDate == null ? "" : beginDate;
        String e = endDate == null ? "" : endDate;
        Long supplierId = TenantContext.getSupplierId(request.getHeader("Authorization"));
        Map<String, Object> summary = orderMapper.statementSummaryBySupplier(b, e, supplierId);
        Map<String, Object> row = new java.util.HashMap<>();
        row.put("statementNo", "STMT-" + b.replace("-", "") + "-" + e.replace("-", ""));
        row.put("period", (b.isEmpty() ? "起始" : b) + " ~ " + (e.isEmpty() ? "至今" : e));
        row.put("orderCount", summary.getOrDefault("orderCount", 0));
        row.put("totalAmount", summary.getOrDefault("totalAmount", 0));
        row.put("settledAmount", summary.getOrDefault("settledAmount", 0));
        row.put("settled", false);
        row.put("createdAt", LocalDateTime.now().toString());
        return Result.ok(Map.of(
                "total", 1,
                "list", List.of(row),
                "summary", Map.of(
                        "totalAmount", summary.getOrDefault("totalAmount", 0),
                        "settledAmount", summary.getOrDefault("settledAmount", 0))));
    }
}
