package com.minichain.product.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.product.entity.Sku;
import com.minichain.product.entity.SkuBarcode;
import com.minichain.product.mapper.SkuBarcodeMapper;
import com.minichain.product.mapper.SkuMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * SKU 服务：分页查询（名称/条码/类目）、新增（含一品多码）、上下架
 */
@Service
@RequiredArgsConstructor
public class SkuService {

    private static final DateTimeFormatter CODE_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final SkuMapper skuMapper;
    private final SkuBarcodeMapper skuBarcodeMapper;

    /**
     * 分页查询：支持按名称/条码（含副条码）/类目过滤，按 org 隔离
     */
    public Page<Sku> page(long page, long size, String name, String barcode, Long categoryId, Long orgId) {
        final List<Long> skuIds;
        if (StringUtils.hasText(barcode)) {
            // 一品多码：主条码 + 副条码一起匹配
            skuIds = skuBarcodeMapper.selectList(Wrappers.<SkuBarcode>lambdaQuery()
                            .eq(SkuBarcode::getBarcode, barcode))
                    .stream().map(SkuBarcode::getSkuId).toList();
        } else {
            skuIds = null;
        }

        return skuMapper.selectPage(new Page<>(page, size),
                Wrappers.<Sku>lambdaQuery()
                        .eq(orgId != null, Sku::getOrgId, orgId)
                        .like(StringUtils.hasText(name), Sku::getName, name)
                        .or(StringUtils.hasText(barcode))
                        .and(StringUtils.hasText(barcode), w -> {
                            w.eq(Sku::getBarcode, barcode);
                            if (skuIds != null && !skuIds.isEmpty()) {
                                w.or().in(Sku::getId, skuIds);
                            }
                        })
                        .eq(categoryId != null, Sku::getCategoryId, categoryId)
                        .orderByDesc(Sku::getCreateTime));
    }

    /**
     * 新增 SKU，主条码同步写入一品多码表
     * <p>
     * skuCode 未传时自动生成唯一编码（SKU + 时间戳 + 随机数），
     * 避免数据库 sku_code NOT NULL 无默认值导致插入失败。
     */
    @Transactional
    public void saveSku(Sku sku) {
        if (sku.getStatus() == null) {
            sku.setStatus(1);
        }
        if (!StringUtils.hasText(sku.getSkuCode())) {
            sku.setSkuCode("SKU" + LocalDateTime.now().format(CODE_FMT)
                    + ThreadLocalRandom.current().nextInt(1000, 9999));
        }
        skuMapper.insert(sku);
        if (StringUtils.hasText(sku.getBarcode())) {
            SkuBarcode sb = new SkuBarcode();
            sb.setSkuId(sku.getId());
            sb.setBarcode(sku.getBarcode());
            skuBarcodeMapper.insert(sb);
        }
    }

    /**
     * 编辑 SKU
     */
    public void updateById(Sku sku) {
        skuMapper.updateById(sku);
    }

    /**
     * 上下架
     */
    public void changeStatus(Long id, Integer status) {
        Sku sku = new Sku();
        sku.setId(id);
        sku.setStatus(status);
        skuMapper.updateById(sku);
    }
}
