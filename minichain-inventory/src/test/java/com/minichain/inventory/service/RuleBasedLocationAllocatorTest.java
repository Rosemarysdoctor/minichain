package com.minichain.inventory.service;

import com.minichain.inventory.entity.WarehouseLocation;
import com.minichain.inventory.mapper.InventoryLogMapper;
import com.minichain.inventory.mapper.WarehouseLocationMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * RuleBasedLocationAllocator（智能库位推荐）单元测试
 * 规则：容量校验 -> 热度优先
 */
class RuleBasedLocationAllocatorTest {

    private WarehouseLocationMapper locationMapper;
    private InventoryLogMapper inventoryLogMapper;
    private RuleBasedLocationAllocator allocator;

    @BeforeEach
    void setUp() {
        locationMapper = mock(WarehouseLocationMapper.class);
        inventoryLogMapper = mock(InventoryLogMapper.class);
        allocator = new RuleBasedLocationAllocator(locationMapper, inventoryLogMapper);
    }

    private WarehouseLocation loc(Long id, String zone, int capacity, int heat) {
        WarehouseLocation l = new WarehouseLocation();
        l.setId(id);
        l.setZone(zone);
        l.setCapacity(capacity);
        l.setHeatScore(heat);
        l.setStatus(1);
        return l;
    }

    @Test
    @DisplayName("推荐：容量足够的库位中热度最高者优先")
    void recommendHottestFirst() {
        when(locationMapper.selectList(any())).thenReturn(List.of(
                loc(1L, "A", 100, 50),
                loc(2L, "A", 100, 90),  // 最热
                loc(3L, "A", 100, 70)));
        when(inventoryLogMapper.selectLocationUsedQty()).thenReturn(List.of());

        WarehouseLocation result = allocator.recommend(null, 10L, 5, null);

        assertNotNull(result);
        assertEquals(2L, result.getId());
    }

    @Test
    @DisplayName("容量校验：剩余容量（capacity - 已占用）不足入库量的库位被过滤")
    void capacityFiltered() {
        when(locationMapper.selectList(any())).thenReturn(List.of(
                loc(1L, "A", 100, 90),  // 已占用 98，剩 2，不够 5
                loc(2L, "A", 100, 10))); // 空余充足但热度低
        when(inventoryLogMapper.selectLocationUsedQty()).thenReturn(List.of(
                Map.of("locationId", 1L, "usedQty", 98)));

        WarehouseLocation result = allocator.recommend(null, 10L, 5, null);

        assertEquals(2L, result.getId());
    }

    @Test
    @DisplayName("无可用库位：recommend 返回 null，recommendList 返回空列表")
    void noAvailableLocation() {
        when(locationMapper.selectList(any())).thenReturn(List.of(loc(1L, "A", 10, 50)));
        when(inventoryLogMapper.selectLocationUsedQty()).thenReturn(List.of(
                Map.of("locationId", 1L, "usedQty", 10)));

        assertNull(allocator.recommend(null, 10L, 5, null));
        assertTrue(allocator.recommendList(null, 10L, 5, null).isEmpty());
    }

    @Test
    @DisplayName("recommendList：返回结果按热度降序排列")
    void recommendListSorted() {
        when(locationMapper.selectList(any())).thenReturn(List.of(
                loc(1L, "A", 100, 30),
                loc(2L, "A", 100, 90),
                loc(3L, "A", 100, 60)));
        when(inventoryLogMapper.selectLocationUsedQty()).thenReturn(List.of());

        List<WarehouseLocation> list = allocator.recommendList(null, 10L, 1, null);

        assertEquals(3, list.size());
        assertEquals(2L, list.get(0).getId());
        assertEquals(3L, list.get(1).getId());
        assertEquals(1L, list.get(2).getId());
    }

    @Test
    @DisplayName("占用统计缺失的库位按 0 占用处理，可被推荐")
    void missingUsageTreatedAsZero() {
        when(locationMapper.selectList(any())).thenReturn(List.of(loc(1L, "A", 100, 50)));
        when(inventoryLogMapper.selectLocationUsedQty()).thenReturn(List.of());

        WarehouseLocation result = allocator.recommend(null, 10L, 100, null);

        assertEquals(1L, result.getId());
    }
}
