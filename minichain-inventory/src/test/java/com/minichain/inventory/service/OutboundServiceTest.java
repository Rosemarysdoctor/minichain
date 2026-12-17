package com.minichain.inventory.service;

import com.minichain.common.BizException;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.entity.OutboundOrder;
import com.minichain.inventory.entity.OutboundOrderItem;
import com.minichain.inventory.mapper.InventoryMapper;
import com.minichain.inventory.mapper.OutboundOrderItemMapper;
import com.minichain.inventory.mapper.OutboundOrderMapper;
import com.minichain.inventory.util.DistributedLockUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * OutboundService 单元测试：创建 / FEFO 拣货 / 复核发货（全 Mock）
 */
class OutboundServiceTest {

    private OutboundOrderMapper orderMapper;
    private OutboundOrderItemMapper itemMapper;
    private InventoryMapper inventoryMapper;
    private InboundService inboundService;
    private DistributedLockUtil lockUtil;
    private OutboundService service;

    @BeforeEach
    void setUp() {
        orderMapper = mock(OutboundOrderMapper.class);
        itemMapper = mock(OutboundOrderItemMapper.class);
        inventoryMapper = mock(InventoryMapper.class);
        inboundService = mock(InboundService.class);
        lockUtil = mock(DistributedLockUtil.class);
        service = new OutboundService(orderMapper, itemMapper, inventoryMapper, inboundService, lockUtil);
    }

    private OutboundOrder order(Long id, String status) {
        OutboundOrder o = new OutboundOrder();
        o.setId(id);
        o.setOutboundNo("OB001");
        o.setOrgId(1L);
        o.setStatus(status);
        return o;
    }

    private OutboundOrderItem item(Long id, Long orderId, Long skuId, int qty, int picked) {
        OutboundOrderItem i = new OutboundOrderItem();
        i.setId(id);
        i.setOrderId(orderId);
        i.setSkuId(skuId);
        i.setQty(qty);
        i.setPickedQty(picked);
        return i;
    }

    private Inventory batch(String batchNo, int qty, int locked, Long locationId) {
        Inventory inv = new Inventory();
        inv.setSkuId(10L);
        inv.setBatchNo(batchNo);
        inv.setQty(qty);
        inv.setLockedQty(locked);
        inv.setLocationId(locationId);
        inv.setExpiryDate(LocalDate.now().plusDays(30));
        inv.setCreateTime(LocalDateTime.now());
        inv.setOrgId(1L);
        return inv;
    }

    @Test
    @DisplayName("create：生成单号、置 WAIT_PICK，明细初始化 pickedQty=0")
    void create() {
        OutboundOrder o = new OutboundOrder();
        OutboundOrderItem i = new OutboundOrderItem();
        i.setSkuId(10L);
        i.setQty(5);

        OutboundOrder created = service.create(o, List.of(i));

        assertNotNull(created.getOutboundNo());
        assertTrue(created.getOutboundNo().startsWith("OB"));
        assertEquals("WAIT_PICK", created.getStatus());
        assertEquals(0, i.getPickedQty());
        verify(orderMapper).insert(o);
        verify(itemMapper).insert(i);
    }

    @Test
    @DisplayName("scanPick 全流程：FEFO 锁定批次库存，全部拣完流转 WAIT_REVIEW，锁最终释放")
    void scanPickSuccess() {
        when(orderMapper.selectById(1L)).thenReturn(order(1L, "WAIT_PICK"));
        OutboundOrderItem it = item(11L, 1L, 10L, 5, 0);
        when(itemMapper.selectOne(any())).thenReturn(it);
        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn("tok");
        Inventory b = batch("B1", 10, 0, 7L);
        when(inventoryMapper.selectList(any())).thenReturn(List.of(b));
        // 第二次 selectList 返回明细列表（allPicked 判定）
        when(itemMapper.selectList(any())).thenAnswer(inv -> List.of(it));

        service.scanPick(1L, 10L, 5, 1L);

        assertEquals(5, it.getPickedQty());
        assertEquals(5, b.getLockedQty()); // 锁定增加
        assertNotNull(it.getAllocDetail()); // FEFO 分配明细落库
        assertEquals("B1", it.getBatchNo());
        verify(inboundService).writeLog(eq(10L), eq("B1"), any(), eq("LOCK"), eq(5), anyString(), anyString(), eq(1L));
        // 全部拣完 -> WAIT_REVIEW
        verify(orderMapper).updateById(argThat((OutboundOrder o) -> "WAIT_REVIEW".equals(o.getStatus())));
        verify(lockUtil).unlock("outbound:sku:10", "tok");
    }

    @Test
    @DisplayName("scanPick 部分拣货：未拣完流转 PICKING")
    void scanPickPartial() {
        when(orderMapper.selectById(1L)).thenReturn(order(1L, "PICKING"));
        OutboundOrderItem it = item(11L, 1L, 10L, 10, 0);
        when(itemMapper.selectOne(any())).thenReturn(it);
        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn("tok");
        when(inventoryMapper.selectList(any())).thenReturn(List.of(batch("B1", 10, 0, 7L)));
        when(itemMapper.selectList(any())).thenAnswer(inv -> List.of(it));

        service.scanPick(1L, 10L, 3, 1L);

        verify(orderMapper).updateById(argThat((OutboundOrder o) -> "PICKING".equals(o.getStatus())));
    }

    @Test
    @DisplayName("scanPick 异常路径：非法数量/单不存在/状态非法/明细缺失/超拣/锁失败")
    void scanPickErrors() {
        assertThrows(BizException.class, () -> service.scanPick(1L, 10L, 0, 1L));

        when(orderMapper.selectById(1L)).thenReturn(null);
        assertThrows(BizException.class, () -> service.scanPick(1L, 10L, 1, 1L));

        when(orderMapper.selectById(1L)).thenReturn(order(1L, "SHIPPED"));
        assertThrows(BizException.class, () -> service.scanPick(1L, 10L, 1, 1L));

        when(orderMapper.selectById(1L)).thenReturn(order(1L, "WAIT_PICK"));
        when(itemMapper.selectOne(any())).thenReturn(null);
        assertThrows(BizException.class, () -> service.scanPick(1L, 10L, 1, 1L));

        when(itemMapper.selectOne(any())).thenReturn(item(11L, 1L, 10L, 5, 5));
        assertThrows(BizException.class, () -> service.scanPick(1L, 10L, 1, 1L));

        when(itemMapper.selectOne(any())).thenReturn(item(11L, 1L, 10L, 5, 0));
        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn(null);
        assertThrows(BizException.class, () -> service.scanPick(1L, 10L, 1, 1L));
    }

    @Test
    @DisplayName("ship 全流程：扣减 qty 与 lockedQty，写 OUT 流水，置 SHIPPED")
    void shipSuccess() {
        when(orderMapper.selectById(1L)).thenReturn(order(1L, "WAIT_REVIEW"));
        OutboundOrderItem it = item(11L, 1L, 10L, 5, 5);
        it.setBatchNo("B1");
        it.setLocationId(7L);
        // allocDetail 为 null -> 兼容旧数据单批次路径
        when(itemMapper.selectList(any())).thenReturn(List.of(it));
        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn("tok");
        Inventory inv = batch("B1", 10, 5, 7L);
        when(inventoryMapper.selectOne(any())).thenReturn(inv);

        service.ship(1L, 1L);

        assertEquals(5, inv.getQty());       // 10 - 5
        assertEquals(0, inv.getLockedQty()); // 5 - 5
        verify(inboundService).writeLog(eq(10L), eq("B1"), eq(7L), eq("OUT"), eq(5), eq("OB001"), anyString(), eq(1L));
        verify(orderMapper).updateById(argThat((OutboundOrder o) -> "SHIPPED".equals(o.getStatus())));
        verify(lockUtil).unlock("outbound:sku:10", "tok");
    }

    @Test
    @DisplayName("ship 按 allocDetail JSON 跨批次扣减")
    void shipWithAllocDetail() {
        when(orderMapper.selectById(1L)).thenReturn(order(1L, "WAIT_REVIEW"));
        OutboundOrderItem it = item(11L, 1L, 10L, 8, 8);
        it.setAllocDetail("[{\"batchNo\":\"B1\",\"locationId\":null,\"expiryDate\":null,\"qty\":5},"
                + "{\"batchNo\":\"B2\",\"locationId\":null,\"expiryDate\":null,\"qty\":3}]");
        when(itemMapper.selectList(any())).thenReturn(List.of(it));
        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn("tok");
        Inventory b1 = batch("B1", 10, 5, null);
        Inventory b2 = batch("B2", 10, 3, null);
        when(inventoryMapper.selectOne(any())).thenReturn(b1).thenReturn(b2);

        service.ship(1L, 1L);

        assertEquals(5, b1.getQty());
        assertEquals(0, b1.getLockedQty());
        assertEquals(7, b2.getQty());
        assertEquals(0, b2.getLockedQty());
    }

    @Test
    @DisplayName("ship 异常路径：单不存在/状态非法/批次库存不足/锁失败")
    void shipErrors() {
        when(orderMapper.selectById(1L)).thenReturn(null);
        assertThrows(BizException.class, () -> service.ship(1L, 1L));

        when(orderMapper.selectById(1L)).thenReturn(order(1L, "WAIT_PICK"));
        assertThrows(BizException.class, () -> service.ship(1L, 1L));

        when(orderMapper.selectById(1L)).thenReturn(order(1L, "WAIT_REVIEW"));
        OutboundOrderItem it = item(11L, 1L, 10L, 5, 5);
        it.setBatchNo("B1");
        when(itemMapper.selectList(any())).thenReturn(List.of(it));
        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn("tok");
        Inventory inv = batch("B1", 2, 2, null); // 库存不足
        when(inventoryMapper.selectOne(any())).thenReturn(inv);
        assertThrows(BizException.class, () -> service.ship(1L, 1L));

        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn(null);
        assertThrows(BizException.class, () -> service.ship(1L, 1L));
    }
}
