package com.minichain.inventory.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.mapper.InventoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 库存查询
 */
@RestController
@RequestMapping("/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryMapper inventoryMapper;

    @GetMapping("/page")
    public Result<PageResult<Inventory>> page(@RequestParam(defaultValue = "1") long page,
                                              @RequestParam(defaultValue = "10") long size,
                                              @RequestParam(required = false) Long skuId,
                                              @RequestParam(required = false) String batchNo) {
        Page<Inventory> p = inventoryMapper.selectPage(new Page<>(page, size),
                Wrappers.<Inventory>lambdaQuery()
                        .eq(skuId != null, Inventory::getSkuId, skuId)
                        .eq(batchNo != null && !batchNo.isBlank(), Inventory::getBatchNo, batchNo)
                        .orderByAsc(Inventory::getExpiryDate));
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }
}
