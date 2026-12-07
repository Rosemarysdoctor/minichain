package com.minichain.purchase.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.minichain.common.BizException;
import com.minichain.common.Result;
import com.minichain.common.TenantContext;
import com.minichain.purchase.entity.OrgSupplier;
import com.minichain.purchase.entity.Supplier;
import com.minichain.purchase.mapper.OrgSupplierMapper;
import com.minichain.purchase.mapper.SupplierMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 老板(组织) ↔ 供应商 绑定关系管理
 * <p>
 * 老板登录后，可绑定/解绑供应商；绑定后该供应商可给老板供货。
 */
@RestController
@RequestMapping("/supplier/relation")
@RequiredArgsConstructor
public class SupplierRelationController {

    private final SupplierMapper supplierMapper;
    private final OrgSupplierMapper orgSupplierMapper;

    /**
     * 老板已绑定的供应商列表
     */
    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list(HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        if (orgId == null) {
            throw new BizException(403, "仅老板账号可管理供应商");
        }
        return Result.ok(orgSupplierMapper.listByOrg(orgId));
    }

    /**
     * 全平台供应商池（供老板绑定选择）
     */
    @GetMapping("/pool")
    public Result<List<Supplier>> pool() {
        return Result.ok(supplierMapper.selectList(
                Wrappers.<Supplier>lambdaQuery().eq(Supplier::getStatus, 1)
                        .orderByDesc(Supplier::getCreateTime)));
    }

    /**
     * 老板绑定供应商：body { supplierId }
     */
    @PostMapping("/bind")
    public Result<Void> bind(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        if (orgId == null) {
            throw new BizException(403, "仅老板账号可绑定供应商");
        }
        Long supplierId = body.get("supplierId") == null ? null
                : Long.valueOf(body.get("supplierId").toString());
        if (supplierId == null) {
            throw new BizException("supplierId 不能为空");
        }
        Long exists = orgSupplierMapper.selectCount(
                Wrappers.<OrgSupplier>lambdaQuery()
                        .eq(OrgSupplier::getOrgId, orgId)
                        .eq(OrgSupplier::getSupplierId, supplierId));
        if (exists != null && exists > 0) {
            throw new BizException("该供应商已绑定");
        }
        OrgSupplier rel = new OrgSupplier();
        rel.setOrgId(orgId);
        rel.setSupplierId(supplierId);
        rel.setStatus(1);
        orgSupplierMapper.insert(rel);
        return Result.ok();
    }

    /**
     * 老板解绑供应商：body { supplierId }
     */
    @PostMapping("/unbind")
    public Result<Void> unbind(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        if (orgId == null) {
            throw new BizException(403, "仅老板账号可解绑供应商");
        }
        Long supplierId = body.get("supplierId") == null ? null
                : Long.valueOf(body.get("supplierId").toString());
        if (supplierId == null) {
            throw new BizException("supplierId 不能为空");
        }
        orgSupplierMapper.delete(Wrappers.<OrgSupplier>lambdaQuery()
                .eq(OrgSupplier::getOrgId, orgId)
                .eq(OrgSupplier::getSupplierId, supplierId));
        return Result.ok();
    }
}
