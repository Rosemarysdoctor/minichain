package com.minichain.product.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.common.TenantContext;
import com.minichain.product.entity.Sku;
import com.minichain.product.entity.SkuBarcode;
import com.minichain.product.mapper.SkuBarcodeMapper;
import com.minichain.product.mapper.SkuMapper;
import com.minichain.product.service.SkuService;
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
 * SKU 管理
 */
@RestController
@RequestMapping("/sku")
@RequiredArgsConstructor
public class SkuController {

    private final SkuService skuService;
    private final SkuMapper skuMapper;
    private final SkuBarcodeMapper skuBarcodeMapper;

    /**
     * 扁平 SKU 列表（供下拉框/选择器使用），按当前用户 org 隔离
     */
    @GetMapping("/list")
    public Result<List<Sku>> list(HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        return Result.ok(skuMapper.selectList(Wrappers.<Sku>lambdaQuery()
                .eq(Sku::getStatus, 1)
                .eq(orgId != null, Sku::getOrgId, orgId)
                .orderByDesc(Sku::getCreateTime)));
    }

    /**
     * 按条码查 SKU（支持主条码 + 副条码，一品多码）
     */
    @GetMapping("/by-barcode")
    public Result<Sku> byBarcode(@RequestParam String barcode) {
        if (barcode == null || barcode.isBlank()) {
            return Result.ok(null);
        }
        // 主条码直接匹配
        Sku sku = skuMapper.selectOne(Wrappers.<Sku>lambdaQuery().eq(Sku::getBarcode, barcode));
        if (sku != null) {
            return Result.ok(sku);
        }
        // 副条码（一品多码）
        SkuBarcode sb = skuBarcodeMapper.selectOne(Wrappers.<SkuBarcode>lambdaQuery()
                .eq(SkuBarcode::getBarcode, barcode));
        if (sb != null) {
            return Result.ok(skuMapper.selectById(sb.getSkuId()));
        }
        return Result.ok(null);
    }

    @GetMapping("/page")
    public Result<PageResult<Sku>> page(@RequestParam(defaultValue = "1") long page,
                                        @RequestParam(defaultValue = "10") long size,
                                        @RequestParam(required = false) String name,
                                        @RequestParam(required = false) String barcode,
                                        @RequestParam(required = false) Long categoryId,
                                        HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Page<Sku> p = skuService.page(page, size, name, barcode, categoryId, orgId);
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    @PostMapping
    public Result<Void> save(@RequestBody Sku sku, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        if (orgId != null) {
            sku.setOrgId(orgId);
        }
        skuService.saveSku(sku);
        return Result.ok();
    }

    /**
     * 编辑 SKU
     */
    @PostMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody Sku sku) {
        sku.setId(id);
        skuService.updateById(sku);
        return Result.ok();
    }

    /**
     * 上下架：status 1-上架 0-下架
     */
    @PostMapping("/{id}/status/{status}")
    public Result<Void> changeStatus(@PathVariable Long id, @PathVariable Integer status) {
        skuService.changeStatus(id, status);
        return Result.ok();
    }

    /**
     * 批量导入占位接口
     * <p>
     * TODO 扩展点：使用 Apache POI / EasyExcel 解析 Excel，
     * 校验 skuCode/barcode 唯一性、categoryId 存在性，逐条落库并返回导入结果明细（成功/失败行）。
     */
    @PostMapping("/import")
    public Result<Map<String, Object>> importExcel(@RequestBody List<Map<String, Object>> rows) {
        int success = 0;
        List<Map<String, Object>> failedRows = List.of();
        // TODO 1. 解析 Excel 文件（MultipartFile + EasyExcel）
        // TODO 2. 校验必填列与唯一索引冲突
        // TODO 3. 批量插入 sku / sku_barcode
        return Result.ok(Map.of(
                "total", rows == null ? 0 : rows.size(),
                "success", success,
                "failedRows", failedRows,
                "message", "导入骨架：解析逻辑待实现（见 TODO）"));
    }
}
