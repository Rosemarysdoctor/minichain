package com.minichain.inventory.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.PageResult;
import com.minichain.common.Result;
import com.minichain.common.TenantContext;
import com.minichain.inventory.mapper.InventoryLogMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 库存流水台账：所有库存变动的审计追溯
 */
@RestController
@RequestMapping("/inventory/log")
@RequiredArgsConstructor
public class InventoryLogController {

    private final InventoryLogMapper inventoryLogMapper;

    /**
     * 流水分页查询
     * 筛选：skuId / opType(IN/OUT/LOCK/ADJUST/LOSS) / bizNo / 时间范围
     */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(@RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "10") long size,
                                                        @RequestParam(required = false) Long skuId,
                                                        @RequestParam(required = false) String opType,
                                                        @RequestParam(required = false) String bizNo,
                                                        @RequestParam(required = false) String beginDate,
                                                        @RequestParam(required = false) String endDate,
                                                        HttpServletRequest request) {
        Long orgId = TenantContext.getOrgId(request.getHeader("Authorization"));
        Page<Map<String, Object>> p = new Page<>(page, size);
        List<Map<String, Object>> records = inventoryLogMapper.selectLogView(p, orgId, skuId, opType, bizNo, beginDate, endDate);
        return Result.ok(PageResult.of(p.getTotal(), records));
    }
}
