package com.minichain.inventory.service;

import com.minichain.common.BizException;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.entity.LossReport;
import com.minichain.inventory.mapper.InventoryMapper;
import com.minichain.inventory.mapper.LossReportMapper;
import com.minichain.inventory.util.DistributedLockUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * LossReportService 单元测试：登记 / 审批 / 处理核销
 */
class LossReportServiceTest {

    private LossReportMapper lossReportMapper;
    private InventoryMapper inventoryMapper;
    private InboundService inboundService;
    private DistributedLockUtil lockUtil;
    private LossReportService service;

    @BeforeEach
    void setUp() {
        lossReportMapper = mock(LossReportMapper.class);
        inventoryMapper = mock(InventoryMapper.class);
        inboundService = mock(InboundService.class);
        lockUtil = mock(DistributedLockUtil.class);
        service = new LossReportService(lossReportMapper, inventoryMapper, inboundService, lockUtil);
    }

    private LossReport report(Long id, String status, int qty) {
        LossReport r = new LossReport();
        r.setId(id);
        r.setLossNo("LR001");
        r.setSkuId(10L);
        r.setBatchNo("B1");
        r.setLocationId(7L);
        r.setQty(qty);
        r.setReason("破损");
        r.setStatus(status);
        return r;
    }

    @Test
    @DisplayName("create：生成报损单号，置 PENDING_APPROVAL")
    void create() {
        LossReport r = new LossReport();
        LossReport created = service.create(r);

        assertNotNull(created.getLossNo());
        assertTrue(created.getLossNo().startsWith("LR"));
        assertEquals("PENDING_APPROVAL", created.getStatus());
        verify(lossReportMapper).insert(r);
    }

    @Test
    @DisplayName("approve：PENDING_APPROVAL -> APPROVED，记录审批人")
    void approve() {
        LossReport r = report(1L, "PENDING_APPROVAL", 3);
        when(lossReportMapper.selectById(1L)).thenReturn(r);

        service.approve(1L, "王五");

        assertEquals("APPROVED", r.getStatus());
        assertEquals("王五", r.getApprover());
        verify(lossReportMapper).updateById(r);
    }

    @Test
    @DisplayName("approve：非待审批状态拒绝（防重复审批）")
    void approveIllegalStatus() {
        when(lossReportMapper.selectById(1L)).thenReturn(report(1L, "PROCESSED", 3));
        assertThrows(BizException.class, () -> service.approve(1L, "王五"));
        verify(lossReportMapper, never()).updateById(any(LossReport.class));
    }

    @Test
    @DisplayName("process：APPROVED -> PROCESSED，核销库存并写 LOSS 流水")
    void process() {
        when(lossReportMapper.selectById(1L)).thenReturn(report(1L, "APPROVED", 3));
        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn("tok");
        Inventory inv = new Inventory();
        inv.setQty(10);
        inv.setLockedQty(0);
        when(inventoryMapper.selectOne(any())).thenReturn(inv);

        LossReport r = lossReportMapper.selectById(1L);
        service.process(1L, 1L);

        assertEquals(7, inv.getQty());
        verify(inventoryMapper).updateById(inv);
        verify(inboundService).writeLog(eq(10L), eq("B1"), eq(7L), eq("LOSS"), eq(3),
                eq("LR001"), contains("破损"), eq(1L));
        assertEquals("PROCESSED", r.getStatus());
        verify(lockUtil).unlock("loss:sku:10", "tok");
    }

    @Test
    @DisplayName("process 异常路径：单不存在/状态非法/库存不足/锁失败")
    void processErrors() {
        when(lossReportMapper.selectById(1L)).thenReturn(null);
        assertThrows(BizException.class, () -> service.process(1L, 1L));

        when(lossReportMapper.selectById(1L)).thenReturn(report(1L, "PENDING_APPROVAL", 3));
        assertThrows(BizException.class, () -> service.process(1L, 1L));

        when(lossReportMapper.selectById(1L)).thenReturn(report(1L, "APPROVED", 3));
        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn("tok");
        Inventory inv = new Inventory();
        inv.setQty(2); // 不足 3
        when(inventoryMapper.selectOne(any())).thenReturn(inv);
        assertThrows(BizException.class, () -> service.process(1L, 1L));

        when(lockUtil.lock(anyString(), any(Duration.class), any(Duration.class))).thenReturn(null);
        assertThrows(BizException.class, () -> service.process(1L, 1L));
    }
}
