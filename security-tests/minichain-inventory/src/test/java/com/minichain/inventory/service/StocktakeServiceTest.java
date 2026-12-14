package com.minichain.inventory.service;

import com.minichain.common.BizException;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.entity.InventoryLog;
import com.minichain.inventory.entity.StocktakeOrder;
import com.minichain.inventory.entity.StocktakeOrderItem;
import com.minichain.inventory.mapper.InventoryLogMapper;
import com.minichain.inventory.mapper.InventoryMapper;
import com.minichain.inventory.mapper.StocktakeOrderItemMapper;
import com.minichain.inventory.mapper.StocktakeOrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * StocktakeService 单元测试：创建盘点 / 提交实盘 / 差异复核调整
 */
class StocktakeServiceTest {

    private StocktakeOrderMapper orderMapper;
    private StocktakeOrderItemMapper itemMapper;
    private InventoryMapper inventoryMapper;
    private InventoryLogMapper logMapper;
    private StocktakeService service;

    @BeforeEach
    void setUp() {
        orderMapper = mock(StocktakeOrderMapper.class);
        itemMapper = mock(StocktakeOrderItemMapper.class);
        inventoryMapper = mock(InventoryMapper.class);
        logMapper = mock(InventoryLogMapper.class);
        service = new StocktakeService(orderMapper, itemMapper, inventoryMapper, logMapper);
    }

    private StocktakeOrder order(Long id, String status) {
        StocktakeOrder o = new StocktakeOrder();
        o.setId(id);
        o.setStocktakeNo("ST001");
        o.setOrgId(1L);
        o.setStatus(status);
        return o;
    }

    private StocktakeOrderItem item(Long id, int systemQty, Integer diff) {
        StocktakeOrderItem i = new StocktakeOrderItem();
        i.setId(id);
        i.setOrderId(1L);
        i.setSkuId(10L);
        i.setBatchNo("B1");
        i.setLocationId(7L);
        i.setSystemQty(systemQty);
        i.setDiffQty(diff);
        return i;
    }

    @Test
    @DisplayName("create：按账面库存快照生成盘点明细，置 WAIT_COUNT")
    void create() {
        Inventory inv = new Inventory();
        inv.setSkuId(10L);
        inv.setBatchNo("B1");
        inv.setLocationId(7L);
        inv.setQty(20);
        when(inventoryMapper.selectList(any())).thenReturn(List.of(inv));

        StocktakeOrder created = service.create("A区", "月度盘点", 1L);

        assertNotNull(created.getStocktakeNo());
        assertTrue(created.getStocktakeNo().startsWith("ST"));
        assertEquals("WAIT_COUNT", created.getStatus());
        assertEquals(1L, created.getOrgId());
        verify(orderMapper).insert(created);
        ArgumentCaptor<StocktakeOrderItem> captor = ArgumentCaptor.forClass(StocktakeOrderItem.class);
        verify(itemMapper).insert(captor.capture());
        assertEquals(20, captor.getValue().getSystemQty());
        assertEquals(0, captor.getValue().getDiffQty());
    }

    @Test
    @DisplayName("submitResult：实盘数量回写并计算差异，流转 WAIT_REVIEW")
    void submitResult() {
        when(orderMapper.selectById(1L)).thenReturn(order(1L, "WAIT_COUNT"));
        StocktakeOrderItem it = item(11L, 20, 0);
        when(itemMapper.selectList(any())).thenReturn(List.of(it));

        service.submitResult(1L, Map.of(11L, 18));

        assertEquals(18, it.getActualQty());
        assertEquals(-2, it.getDiffQty());
        verify(itemMapper).updateById(it);
        verify(orderMapper).updateById(argThat((StocktakeOrder o) -> "WAIT_REVIEW".equals(o.getStatus())));
    }

    @Test
    @DisplayName("submitResult 异常：单不存在 / 状态非法")
    void submitResultErrors() {
        when(orderMapper.selectById(1L)).thenReturn(null);
        assertThrows(BizException.class, () -> service.submitResult(1L, Map.of()));

        when(orderMapper.selectById(1L)).thenReturn(order(1L, "FINISHED"));
        assertThrows(BizException.class, () -> service.submitResult(1L, Map.of()));
    }

    @Test
    @DisplayName("review 通过：按差异调整库存、写 ADJUST 流水、置 FINISHED")
    void reviewApproved() {
        when(orderMapper.selectById(1L)).thenReturn(order(1L, "WAIT_REVIEW"));
        StocktakeOrderItem it = item(11L, 20, -2);
        when(itemMapper.selectList(any())).thenReturn(List.of(it));
        Inventory inv = new Inventory();
        inv.setQty(20);
        when(inventoryMapper.selectOne(any())).thenReturn(inv);

        service.review(1L, true, "李四", 1L);

        assertEquals(18, inv.getQty());
        verify(inventoryMapper).updateById(inv);
        ArgumentCaptor<InventoryLog> logCaptor = ArgumentCaptor.forClass(InventoryLog.class);
        verify(logMapper).insert(logCaptor.capture());
        assertEquals("ADJUST", logCaptor.getValue().getOpType());
        assertEquals(-2, logCaptor.getValue().getQty());
        verify(orderMapper).updateById(argThat((StocktakeOrder o) -> "FINISHED".equals(o.getStatus())));
    }

    @Test
    @DisplayName("review 通过：差异为 0 的明细直接跳过不调整")
    void reviewApprovedSkipsZeroDiff() {
        when(orderMapper.selectById(1L)).thenReturn(order(1L, "WAIT_REVIEW"));
        when(itemMapper.selectList(any())).thenReturn(List.of(item(11L, 20, 0)));

        service.review(1L, true, "李四", 1L);

        verify(inventoryMapper, never()).updateById(any(Inventory.class));
        verify(logMapper, never()).insert(any(InventoryLog.class));
    }

    @Test
    @DisplayName("review 不通过：退回 COUNTING，不调整库存")
    void reviewRejected() {
        when(orderMapper.selectById(1L)).thenReturn(order(1L, "WAIT_REVIEW"));

        service.review(1L, false, "李四", 1L);

        verify(orderMapper).updateById(argThat((StocktakeOrder o) -> "COUNTING".equals(o.getStatus())));
        verify(inventoryMapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("review 异常：单不存在 / 非待复核 / 调整后库存为负 / 库存记录缺失")
    void reviewErrors() {
        when(orderMapper.selectById(1L)).thenReturn(null);
        assertThrows(BizException.class, () -> service.review(1L, true, "x", 1L));

        when(orderMapper.selectById(1L)).thenReturn(order(1L, "COUNTING"));
        assertThrows(BizException.class, () -> service.review(1L, true, "x", 1L));

        when(orderMapper.selectById(1L)).thenReturn(order(1L, "WAIT_REVIEW"));
        when(itemMapper.selectList(any())).thenReturn(List.of(item(11L, 5, -10)));
        Inventory inv = new Inventory();
        inv.setQty(5);
        when(inventoryMapper.selectOne(any())).thenReturn(inv);
        BizException e = assertThrows(BizException.class, () -> service.review(1L, true, "x", 1L));
        assertTrue(e.getMessage().contains("为负"));

        when(inventoryMapper.selectOne(any())).thenReturn(null);
        assertThrows(BizException.class, () -> service.review(1L, true, "x", 1L));
    }
}
