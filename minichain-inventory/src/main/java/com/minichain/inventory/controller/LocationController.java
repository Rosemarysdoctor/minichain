package com.minichain.inventory.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.inventory.entity.AlertRecord;
import com.minichain.inventory.entity.WarehouseLocation;
import com.minichain.inventory.mapper.WarehouseLocationMapper;
import com.minichain.inventory.service.LocationAllocator;
import com.minichain.inventory.service.StockAlertService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 库位管理 + 智能推荐 + 预警查询
 */
@RestController
@RequestMapping("/location")
@RequiredArgsConstructor
public class LocationController {

    private final WarehouseLocationMapper locationMapper;
    private final LocationAllocator locationAllocator;
    private final StockAlertService stockAlertService;

    /**
     * 库位推荐接口（策略模式：LocationAllocator 实现）
     * 返回候选库位列表（按热度降序）
     */
    @GetMapping("/recommend")
    public Result<List<WarehouseLocation>> recommend(@RequestParam(required = false) Long categoryId,
                                                     @RequestParam Long skuId,
                                                     @RequestParam(defaultValue = "1") Integer qty) {
        List<WarehouseLocation> locations = locationAllocator.recommendList(categoryId, skuId, qty == null ? 1 : qty);
        return Result.ok(locations);
    }

    @GetMapping("/page")
    public Result<PageResult<WarehouseLocation>> page(@RequestParam(defaultValue = "1") long page,
                                                      @RequestParam(defaultValue = "10") long size,
                                                      @RequestParam(required = false) String zone) {
        Page<WarehouseLocation> p = locationMapper.selectPage(new Page<>(page, size),
                Wrappers.<WarehouseLocation>lambdaQuery()
                        .eq(zone != null && !zone.isBlank(), WarehouseLocation::getZone, zone)
                        .orderByDesc(WarehouseLocation::getHeatScore));
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    @PostMapping
    public Result<Void> save(@RequestBody WarehouseLocation location) {
        locationMapper.insert(location);
        return Result.ok();
    }

    @PostMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody WarehouseLocation location) {
        location.setId(id);
        locationMapper.updateById(location);
        return Result.ok();
    }

    // ==================== 预警 ====================

    /**
     * 预警记录查询：GET /location/alerts?type=LOW_STOCK
     */
    @GetMapping("/alerts")
    public Result<PageResult<AlertRecord>> alerts(@RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "10") long size,
                                                  @RequestParam(required = false) String type) {
        Page<AlertRecord> p = stockAlertService.pageAlerts(page, size, type);
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }
}
