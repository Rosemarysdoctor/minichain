package com.minichain.inventory.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.inventory.entity.StocktakeOrder;
import com.minichain.inventory.mapper.StocktakeOrderItemMapper;
import com.minichain.inventory.mapper.StocktakeOrderMapper;
import com.minichain.inventory.service.StocktakeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 盘点接口：创建 / PDA 提交 / 复核
 */
@RestController
@RequestMapping("/stocktake")
@RequiredArgsConstructor
public class StocktakeController {

    private final StocktakeService stocktakeService;
    private final StocktakeOrderMapper orderMapper;
    private final StocktakeOrderItemMapper itemMapper;

    @PostMapping("/create")
    public Result<StocktakeOrder> create(@RequestBody Map<String, String> body) {
        return Result.ok(stocktakeService.create(body.get("zone"), body.get("remark")));
    }

    /**
     * PDA 提交盘点结果：{ "itemId": actualQty, ... }
     */
    @PostMapping("/{id}/submit")
    public Result<Void> submit(@PathVariable Long id, @RequestBody Map<Long, Integer> actualMap) {
        stocktakeService.submitResult(id, actualMap);
        return Result.ok();
    }

    /**
     * 差异复核：{ "approved": true, "reviewer": "张三" }
     */
    @PostMapping("/{id}/review")
    public Result<Void> review(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        boolean approved = Boolean.TRUE.equals(body.get("approved"));
        String reviewer = String.valueOf(body.getOrDefault("reviewer", ""));
        stocktakeService.review(id, approved, reviewer);
        return Result.ok();
    }

    @GetMapping("/page")
    public Result<PageResult<StocktakeOrder>> page(@RequestParam(defaultValue = "1") long page,
                                                   @RequestParam(defaultValue = "10") long size) {
        Page<StocktakeOrder> p = orderMapper.selectPage(new Page<>(page, size),
                Wrappers.<StocktakeOrder>lambdaQuery().orderByDesc(StocktakeOrder::getCreateTime));
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    /**
     * 盘点任务列表（PDA 用，等价 page 的 records 精简版）
     */
    @GetMapping("/tasks")
    public Result<List<Map<String, Object>>> tasks() {
        List<StocktakeOrder> list = orderMapper.selectList(
                Wrappers.<StocktakeOrder>lambdaQuery().orderByDesc(StocktakeOrder::getCreateTime));
        return Result.ok(list.stream().map(o -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", o.getId());
            m.put("taskNo", o.getStocktakeNo());
            m.put("status", o.getStatus());
            m.put("createdAt", o.getCreateTime());
            return m;
        }).toList());
    }

    /**
     * 盘点任务详情（含明细，供 PDA 录入实盘数量）
     */
    @GetMapping("/tasks/{id}")
    public Result<Map<String, Object>> taskDetail(@PathVariable Long id) {
        StocktakeOrder order = orderMapper.selectById(id);
        if (order == null) {
            return Result.ok(null);
        }
        Map<String, Object> data = new HashMap<>();
        data.put("id", order.getId());
        data.put("taskNo", order.getStocktakeNo());
        data.put("status", order.getStatus());
        data.put("items", itemMapper.listItems(id));
        return Result.ok(data);
    }
}
