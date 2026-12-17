package com.minichain.inventory.service;

import com.minichain.common.BizException;
import com.minichain.inventory.entity.InboundReceipt;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.entity.InventoryLog;
import com.minichain.inventory.entity.WarehouseLocation;
import com.minichain.inventory.mapper.InboundReceiptMapper;
import com.minichain.inventory.mapper.InventoryLogMapper;
import com.minichain.inventory.mapper.InventoryMapper;
import com.minichain.inventory.mapper.WarehouseLocationMapper;
import com.minichain.inventory.util.DistributedLockUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * InboundService 单元测试：扫码入库 / 直接入库 / 库存流水
 */
class InboundServiceTest {

    private InventoryMapper inventoryMapper;
    private InventoryLogMapper logMapper;
    private InboundReceiptMapper receiptMapper;
    private WarehouseLocationMapper locationMapper;
    private LocationAllocator locationAllocator;
    private DistributedLockUtil lockUtil;
    private InboundService service;

    @BeforeEach
    void setUp() {
        inventoryMapper = mock(InventoryMapper.class);
        logMapper = mock(InventoryLogMapper.class);
        receiptMapper = mock(InboundReceiptMapper.class);
        locationMapper = mock(WarehouseLocationMapper.class);
        locationAllocator = mock(LocationAllocator.class);
        lockUtil = mock(DistributedLockUtil.class);
        service = new InboundService(inventoryMapper, logMapper, receiptMapper,
                locationMapper, locationAllocator, lockUtil);
        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn("tok");
    }

    private WarehouseLocation location(Long id) {
        WarehouseLocation loc = new WarehouseLocation();
        loc.setId(id);
        loc.setLocationCode("A-01-01");
        return loc;
    }

    @Test
    @DisplayName("scanInbound 新批次：初始化库存记录、写 IN 流水、收货单流转 RECEIVING")
    void scanInboundNewBatch() {
        InboundReceipt receipt = new InboundReceipt();
        receipt.setId(1L);
        receipt.setReceiptNo("RN001");
        receipt.setStatus("WAIT_RECEIVE");
        when(receiptMapper.selectById(1L)).thenReturn(receipt);
        when(locationAllocator.recommend(null, 10L, 5, 1L)).thenReturn(location(7L));
        when(inventoryMapper.selectOne(any())).thenReturn(null);

        InboundReceipt result = service.scanInbound(1L, 10L, "B1", LocalDate.now().plusDays(90), 5, 1L);

        ArgumentCaptor<Inventory> invCaptor = ArgumentCaptor.forClass(Inventory.class);
        verify(inventoryMapper).insert(invCaptor.capture());
        assertEquals(10L, invCaptor.getValue().getSkuId());
        assertEquals(5, invCaptor.getValue().getQty());
        assertEquals(7L, invCaptor.getValue().getLocationId());
        assertEquals(1L, invCaptor.getValue().getOrgId());

        ArgumentCaptor<InventoryLog> logCaptor = ArgumentCaptor.forClass(InventoryLog.class);
        verify(logMapper).insert(logCaptor.capture());
        assertEquals("IN", logCaptor.getValue().getOpType());
        assertEquals("RN001", logCaptor.getValue().getBizNo());

        assertEquals("RECEIVING", result.getStatus());
        verify(receiptMapper).updateById(receipt);
        verify(lockUtil).unlock("inbound:sku:10", "tok");
    }

    @Test
    @DisplayName("scanInbound 已有批次：累加数量而非新建记录")
    void scanInboundExistingBatch() {
        InboundReceipt receipt = new InboundReceipt();
        receipt.setStatus("RECEIVING");
        receipt.setReceiptNo("RN001");
        when(receiptMapper.selectById(1L)).thenReturn(receipt);
        when(locationAllocator.recommend(null, 10L, 3, 1L)).thenReturn(location(7L));
        Inventory inv = new Inventory();
        inv.setQty(10);
        inv.setLockedQty(0);
        when(inventoryMapper.selectOne(any())).thenReturn(inv);

        service.scanInbound(1L, 10L, "B1", null, 3, 1L);

        assertEquals(13, inv.getQty());
        verify(inventoryMapper).updateById(inv);
        verify(inventoryMapper, never()).insert(any(Inventory.class));
    }

    @Test
    @DisplayName("scanInbound 异常路径：非法数量/收货单不存在/已完成/无库位/锁失败")
    void scanInboundErrors() {
        assertThrows(BizException.class, () -> service.scanInbound(1L, 10L, "B1", null, 0, 1L));

        when(receiptMapper.selectById(1L)).thenReturn(null);
        assertThrows(BizException.class, () -> service.scanInbound(1L, 10L, "B1", null, 1, 1L));

        InboundReceipt done = new InboundReceipt();
        done.setStatus("FINISHED");
        when(receiptMapper.selectById(1L)).thenReturn(done);
        assertThrows(BizException.class, () -> service.scanInbound(1L, 10L, "B1", null, 1, 1L));

        InboundReceipt ok = new InboundReceipt();
        ok.setStatus("WAIT_RECEIVE");
        when(receiptMapper.selectById(1L)).thenReturn(ok);
        when(locationAllocator.recommend(null, 10L, 1, 1L)).thenReturn(null);
        assertThrows(BizException.class, () -> service.scanInbound(1L, 10L, "B1", null, 1, 1L));

        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn(null);
        assertThrows(BizException.class, () -> service.scanInbound(1L, 10L, "B1", null, 1, 1L));
    }

    @Test
    @DisplayName("directInbound 指定库位：按库位编码定位并入库")
    void directInboundWithLocationCode() {
        when(locationMapper.selectOne(any())).thenReturn(location(7L));
        when(inventoryMapper.selectOne(any())).thenReturn(null);

        service.directInbound(10L, "B1", "A-01-01", 2, 1L);

        verify(locationAllocator, never()).recommend(any(), any(), anyInt(), any());
        verify(inventoryMapper).insert(any(Inventory.class));
        verify(logMapper).insert(argThat((InventoryLog l) -> "IN".equals(l.getOpType())
                && l.getBizNo().startsWith("DIRECT-")));
    }

    @Test
    @DisplayName("directInbound 未指定/找不到库位：退化为智能推荐")
    void directInboundFallbackRecommend() {
        when(locationMapper.selectOne(any())).thenReturn(null); // 编码找不到
        when(locationAllocator.recommend(null, 10L, 2, 1L)).thenReturn(location(8L));
        when(inventoryMapper.selectOne(any())).thenReturn(null);

        service.directInbound(10L, "B1", "BAD-CODE", 2, 1L);

        verify(locationAllocator).recommend(null, 10L, 2, 1L);
        verify(inventoryMapper).insert(argThat((Inventory i) -> i.getLocationId().equals(8L)));
    }

    @Test
    @DisplayName("directInbound 异常路径：非法数量/无库位/锁失败")
    void directInboundErrors() {
        assertThrows(BizException.class, () -> service.directInbound(10L, "B1", null, -1, 1L));

        when(locationAllocator.recommend(any(), any(), anyInt(), any())).thenReturn(null);
        assertThrows(BizException.class, () -> service.directInbound(10L, "B1", null, 1, 1L));

        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn(null);
        when(locationAllocator.recommend(any(), any(), anyInt(), any())).thenReturn(location(7L));
        assertThrows(BizException.class, () -> service.directInbound(10L, "B1", null, 1, 1L));
    }
}
