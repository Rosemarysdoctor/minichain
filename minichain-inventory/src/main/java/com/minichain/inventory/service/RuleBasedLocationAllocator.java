package com.minichain.inventory.service;

import com.minichain.inventory.entity.WarehouseLocation;
import com.minichain.inventory.mapper.InventoryLogMapper;
import com.minichain.inventory.mapper.WarehouseLocationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 规则库位分配器（策略模式实现）
 * <p>
 * 推荐规则（按优先级）：
 * 1. 品类分区：SKU 类目映射到存储区 zone，只在该区选位（TODO 类目-库区映射可配置化）；
 * 2. 容量校验：库位剩余容量（capacity - 已占用）>= 入库数量；
 * 3. 热度优先：heatScore 高的库位优先（出库效率高）。
 */
@Component
@RequiredArgsConstructor
public class RuleBasedLocationAllocator implements LocationAllocator {

    private final WarehouseLocationMapper locationMapper;
    private final InventoryLogMapper inventoryLogMapper;

    @Override
    public WarehouseLocation recommend(Long categoryId, Long skuId, int qty, Long orgId) {
        List<WarehouseLocation> list = recommendList(categoryId, skuId, qty, orgId);
        return list.isEmpty() ? null : list.get(0);
    }

    @Override
    public List<WarehouseLocation> recommendList(Long categoryId, Long skuId, int qty, Long orgId) {
        // TODO 品类-库区映射：应从配置/类目表读取，当前返回 null 表示不限制 zone
        String zone = zoneOfCategory(categoryId);

        // 按组织隔离的可用库位
        List<WarehouseLocation> locations = locationMapper.selectList(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<WarehouseLocation>lambdaQuery()
                        .eq(WarehouseLocation::getStatus, 1)
                        .eq(orgId != null, WarehouseLocation::getOrgId, orgId)
                        .eq(zone != null, WarehouseLocation::getZone, zone));

        // 库位占用统计
        Map<Long, Integer> usedMap = inventoryLogMapper.selectLocationUsedQty().stream()
                .collect(Collectors.toMap(
                        m -> ((Number) m.get("locationId")).longValue(),
                        m -> ((Number) m.get("usedQty")).intValue()));

        return locations.stream()
                .filter(loc -> {
                    int used = usedMap.getOrDefault(loc.getId(), 0);
                    return loc.getCapacity() - used >= qty;
                })
                // 热度分降序：越热越优先，提升拣货效率
                .sorted((a, b) -> Integer.compare(b.getHeatScore(), a.getHeatScore()))
                .collect(Collectors.toList());
    }

    /**
     * TODO 类目 -> 库区映射规则，骨架返回 null（不限制分区）
     */
    private String zoneOfCategory(Long categoryId) {
        return null;
    }
}
