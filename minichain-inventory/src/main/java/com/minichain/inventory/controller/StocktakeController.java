package com.minichain.inventory.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.BizException;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.common.TenantContext;
import com.minichain.inventory.entity.StocktakeOrder;
import com.minichain.inventory.mapper.StocktakeOrderItemMapper;
import com.minichain.inventory.mapper.StocktakeOrderMapper;
import com.minichain.inventory.service.StocktakeService;
import jakarta.servlet.http.HttpServletRequest;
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
 * <p>
 * 安全加固：列表/详情按 orgId 隔离；操作校验归属；复核人从 token 取（防自报家门）。
 */
@RestController
@RequestMapping("/stocktake")
@RequiredArgsConstructor
public class StocktakeController {

    private final StocktakeService stocktakeService;
    private final StocktakeOrderMapper orderMapper;
    private final StocktakeOrderItemMapper itemMapper;

    @PostMapping("/create")
    public Result<StocktakeOrder> create(@RequestBody Map<String, String> body, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        return Result.ok(stocktakeService.create(body.get("zone"), body.get("remark"), orgId));
    }

    /**
     * PDA 提交盘点结果：{ "itemId": actualQty, ... }
     */
    @PostMapping("/{id}/submit")
    public Result<Void> submit(@PathVariable Long id, @RequestBody Map<Long, Integer> actualMap,
                               HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        checkOwnership(id, orgId);
        stocktakeService.submitResult(id, actualMap);
        return Result.ok();
    }

    /**
     * 差异复核：{ "approved": true }
     * 复核人身份从 token 取，不再信任请求体。
     */
    @PostMapping("/{id}/review")
    public Result<Void> review(@PathVariable Long id, @RequestBody Map<String, Object> body,
                               HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        boolean approved = Boolean.TRUE.equals(body.get("approved"));
        String reviewer = TenantContext.getUsername(request.getHeader("Authorization"));
        checkOwnership(id, orgId);
        stocktakeService.review(id, approved, reviewer, orgId);
        return Result.ok();
    }

    @GetMapping("/page")
    public Result<PageResult<StocktakeOrder>> page(@RequestParam(defaultValue = "1") long page,
                                                   @RequestParam(defaultValue = "10") long size,
                                                   HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Page<StocktakeOrder> p = orderMapper.selectPage(new Page<>(page, size),
                Wrappers.<StocktakeOrder>lambdaQuery()
                        .eq(orgId != null, StocktakeOrder::getOrgId, orgId)
                        .orderByDesc(StocktakeOrder::getCreateTime));
        return Result.ok(PageResult.of(p.getTotal(), p.getRecords()));
    }

    /**
     * 盘点任务列表（PDA 用，等价 page 的 records 精简版）
     */
    @GetMapping("/tasks")
    public Result<List<Map<String, Object>>> tasks(HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        List<StocktakeOrder> list = orderMapper.selectList(
                Wrappers.<StocktakeOrder>lambdaQuery()
                        .eq(orgId != null, StocktakeOrder::getOrgId, orgId)
                        .orderByDesc(StocktakeOrder::getCreateTime));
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
    public Result<Map<String, Object>> taskDetail(@PathVariable Long id, HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        StocktakeOrder order = orderMapper.selectById(id);
        if (order == null) {
            return Result.ok(null);
        }
        if (orgId != null && !orgId.equals(order.getOrgId())) {
            throw new BizException(403, "无权查看其他组织的盘点单");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("id", order.getId());
        data.put("taskNo", order.getStocktakeNo());
        data.put("status", order.getStatus());
        data.put("items", itemMapper.listItems(id));
        return Result.ok(data);
    }

    private void checkOwnership(Long id, Long orgId) {
        StocktakeOrder order = orderMapper.selectById(id);
        if (order == null) {
            throw new BizException("盘点单不存在");
        }
        if (orgId != null && !orgId.equals(order.getOrgId())) {
            throw new BizException(403, "无权操作其他组织的盘点单");
        }
    }
}
