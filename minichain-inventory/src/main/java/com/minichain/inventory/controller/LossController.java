package com.minichain.inventory.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.BizException;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.common.TenantContext;
import com.minichain.inventory.entity.LossReport;
import com.minichain.inventory.mapper.LossReportMapper;
import com.minichain.inventory.service.LossReportService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 报损接口：登记 / 审批 / 处理
 * <p>
 * 安全加固（对应审计 #7/#9）：
 * 1. 列表/操作按 orgId 隔离并校验归属；
 * 2. 审批人身份从 token 取，不再信任请求体（防"自报家门"）。
 */
@RestController
@RequestMapping("/loss")
@RequiredArgsConstructor
public class LossController {

    private final LossReportService lossReportService;
    private final LossReportMapper lossReportMapper;

    @PostMapping
    public Result<LossReport> create(@RequestBody LossReport report, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        report.setId(null);
        report.setOrgId(orgId);
        report.setApprover(null);
        return Result.ok(lossReportService.create(report));
    }

    @PostMapping("/{id}/approve")
    public Result<Void> approve(@PathVariable Long id, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        // 审批人从 token 取（用户名），不再信任请求体
        String approver = TenantContext.getUsername(request.getHeader("Authorization"));
        checkOwnership(id, orgId);
        lossReportService.approve(id, approver);
        return Result.ok();
    }

    @PostMapping("/{id}/process")
    public Result<Void> process(@PathVariable Long id, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        checkOwnership(id, orgId);
        lossReportService.process(id, orgId);
        return Result.ok();
    }

    @GetMapping("/page")
    public Result<PageResult<LossReport>> page(@RequestParam(defaultValue = "1") long page,
                                               @RequestParam(defaultValue = "10") long size,
                                               HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Page<LossReport> p = lossReportMapper.selectPage(new Page<>(page, size),
                Wrappers.<LossReport>lambdaQuery()
                        .eq(orgId != null, LossReport::getOrgId, orgId)
                        .orderByDesc(LossReport::getCreateTime));
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    private void checkOwnership(Long id, Long orgId) {
        LossReport report = lossReportMapper.selectById(id);
        if (report == null) {
            throw new BizException("报损单不存在");
        }
        if (orgId != null && !orgId.equals(report.getOrgId())) {
            throw new BizException(403, "无权操作其他组织的报损单");
        }
    }
}
