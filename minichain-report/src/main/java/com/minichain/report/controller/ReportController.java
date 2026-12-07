package com.minichain.report.controller;

import com.minichain.common.Result;
import com.minichain.common.TenantContext;
import com.minichain.report.mapper.ReportMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 报表接口（适配 ECharts / 大屏）
 */
@RestController
@RequestMapping
@RequiredArgsConstructor
public class ReportController {

    private final ReportMapper reportMapper;

    /**
     * 库存周转率（简化：当日出库数量 / 当前库存总量），按天聚合
     */
    @GetMapping("/turnover")
    public Result<List<Map<String, Object>>> turnover(@RequestParam(defaultValue = "30") int days) {
        return Result.ok(reportMapper.turnover(days));
    }

    /**
     * 近 N 天入库趋势
     */
    @GetMapping("/inbound-trend")
    public Result<List<Map<String, Object>>> inboundTrend(@RequestParam(defaultValue = "30") int days) {
        return Result.ok(reportMapper.inboundTrend(days));
    }

    /**
     * 近 N 天出库趋势
     */
    @GetMapping("/outbound-trend")
    public Result<List<Map<String, Object>>> outboundTrend(@RequestParam(defaultValue = "30") int days) {
        return Result.ok(reportMapper.outboundTrend(days));
    }

    /**
     * 大屏汇总：SKU 总数、库存总量、预警数、今日出入库量
     */
    @GetMapping("/dashboard")
    public Result<Map<String, Object>> dashboard() {
        Map<String, Object> data = new HashMap<>();
        data.put("skuTotal", reportMapper.countSku());
        data.put("stockTotal", reportMapper.sumStockQty());
        data.put("alertCount", reportMapper.countAlerts());
        data.put("todayInbound", reportMapper.sumTodayInbound());
        data.put("todayOutbound", reportMapper.sumTodayOutbound());
        return Result.ok(data);
    }

    /**
     * 供货统计（供应商端）：按 SKU 聚合供货量/金额，按当前供应商隔离
     */
    @GetMapping("/supply-stats")
    public Result<List<Map<String, Object>>> supplyStats(@RequestParam(required = false) String beginDate,
                                                         @RequestParam(required = false) String endDate,
                                                         HttpServletRequest request) {
        String b = beginDate == null ? "" : beginDate;
        String e = endDate == null ? "" : endDate;
        Long supplierId = TenantContext.getSupplierId(request.getHeader("Authorization"));
        return Result.ok(reportMapper.supplyStats(b, e, supplierId));
    }
}
