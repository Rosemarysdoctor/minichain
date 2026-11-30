package com.minichain.inventory.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.inventory.entity.LossReport;
import com.minichain.inventory.mapper.LossReportMapper;
import com.minichain.inventory.service.LossReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 报损接口：登记 / 审批 / 处理
 */
@RestController
@RequestMapping("/loss")
@RequiredArgsConstructor
public class LossController {

    private final LossReportService lossReportService;
    private final LossReportMapper lossReportMapper;

    @PostMapping
    public Result<LossReport> create(@RequestBody LossReport report) {
        return Result.ok(lossReportService.create(report));
    }

    @PostMapping("/{id}/approve")
    public Result<Void> approve(@PathVariable Long id, @RequestBody Map<String, String> body) {
        lossReportService.approve(id, body.getOrDefault("approver", ""));
        return Result.ok();
    }

    @PostMapping("/{id}/process")
    public Result<Void> process(@PathVariable Long id) {
        lossReportService.process(id);
        return Result.ok();
    }

    @GetMapping("/page")
    public Result<PageResult<LossReport>> page(@RequestParam(defaultValue = "1") long page,
                                               @RequestParam(defaultValue = "10") long size) {
        Page<LossReport> p = lossReportMapper.selectPage(new Page<>(page, size),
                Wrappers.<LossReport>lambdaQuery().orderByDesc(LossReport::getCreateTime));
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }
}
