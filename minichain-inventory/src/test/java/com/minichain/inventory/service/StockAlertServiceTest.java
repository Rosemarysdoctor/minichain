package com.minichain.inventory.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.inventory.entity.AlertRecord;
import com.minichain.inventory.entity.Inventory;
import com.minichain.inventory.mapper.AlertRecordMapper;
import com.minichain.inventory.mapper.InventoryLogMapper;
import com.minichain.inventory.mapper.InventoryMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * StockAlertService 单元测试：低库存 / 临期 / 呆滞扫描与去重
 */
class StockAlertServiceTest {

    private InventoryMapper inventoryMapper;
    private AlertRecordMapper alertRecordMapper;
    private InventoryLogMapper inventoryLogMapper;
    private StockAlertService service;

    @BeforeEach
    void setUp() {
        inventoryMapper = mock(InventoryMapper.class);
        alertRecordMapper = mock(AlertRecordMapper.class);
        inventoryLogMapper = mock(InventoryLogMapper.class);
        service = new StockAlertService(inventoryMapper, alertRecordMapper, inventoryLogMapper);
        ReflectionTestUtils.setField(service, "expiringDays", 30);
        ReflectionTestUtils.setField(service, "stagnantDays", 90);
    }

    private Inventory inv(Long skuId, String batchNo, int qty, int minQty, LocalDate expiry) {
        Inventory i = new Inventory();
        i.setSkuId(skuId);
        i.setBatchNo(batchNo);
        i.setLocationId(7L);
        i.setQty(qty);
        i.setMinQty(minQty);
        i.setExpiryDate(expiry);
        return i;
    }

    @Test
    @DisplayName("低库存扫描：qty < minQty 的批次写入 LOW_STOCK 预警")
    void scanLowStock() {
        when(inventoryMapper.selectList(any()))
                .thenReturn(List.of(inv(10L, "B1", 3, 10, null)));
        when(alertRecordMapper.selectCount(any())).thenReturn(0L);

        service.scanLowStock();

        ArgumentCaptor<AlertRecord> captor = ArgumentCaptor.forClass(AlertRecord.class);
        verify(alertRecordMapper).insert(captor.capture());
        assertEquals("LOW_STOCK", captor.getValue().getAlertType());
        assertEquals(10L, captor.getValue().getSkuId());
        assertTrue(captor.getValue().getMessage().contains("低于阈值"));
    }

    @Test
    @DisplayName("预警去重：同类型同批次 24h 内已有未处理记录则跳过")
    void alertDeduplication() {
        when(inventoryMapper.selectList(any()))
                .thenReturn(List.of(inv(10L, "B1", 3, 10, null)));
        when(alertRecordMapper.selectCount(any())).thenReturn(1L); // 已有未处理

        service.scanLowStock();

        verify(alertRecordMapper, never()).insert(any(AlertRecord.class));
    }

    @Test
    @DisplayName("临期扫描：写入 EXPIRING 预警并包含效期信息")
    void scanExpiring() {
        when(inventoryMapper.selectList(any()))
                .thenReturn(List.of(inv(10L, "B1", 5, 0, LocalDate.now().plusDays(10))));
        when(alertRecordMapper.selectCount(any())).thenReturn(0L);

        service.scanExpiring();

        ArgumentCaptor<AlertRecord> captor = ArgumentCaptor.forClass(AlertRecord.class);
        verify(alertRecordMapper).insert(captor.capture());
        assertEquals("EXPIRING", captor.getValue().getAlertType());
        assertTrue(captor.getValue().getMessage().contains("临期"));
    }

    @Test
    @DisplayName("呆滞扫描：90 天无流水的批次预警，近期有流水的不预警")
    void scanStagnant() {
        LocalDateTime recent = LocalDateTime.now().minusDays(10);
        when(inventoryLogMapper.selectLastMoveTime()).thenReturn(List.of(
                Map.of("skuId", 10L, "batchNo", "B1", "lastTime", recent)));
        when(inventoryMapper.selectList(any())).thenReturn(List.of(
                inv(10L, "B1", 5, 0, null),   // 有近期流水 -> 不预警
                inv(11L, "B2", 5, 0, null))); // 无流水 -> 预警
        when(alertRecordMapper.selectCount(any())).thenReturn(0L);

        service.scanStagnant();

        ArgumentCaptor<AlertRecord> captor = ArgumentCaptor.forClass(AlertRecord.class);
        verify(alertRecordMapper, times(1)).insert(captor.capture());
        assertEquals("STAGNANT", captor.getValue().getAlertType());
        assertEquals(11L, captor.getValue().getSkuId());
    }

    @Test
    @DisplayName("scan 入口：三类扫描全部执行")
    void scanAll() {
        when(inventoryMapper.selectList(any())).thenReturn(List.of());
        when(inventoryLogMapper.selectLastMoveTime()).thenReturn(List.of());

        service.scan();

        // 低库存 + 临期 + 呆滞各调用一次 selectList
        verify(inventoryMapper, times(3)).selectList(any());
    }

    @Test
    @DisplayName("分页查询预警记录")
    @SuppressWarnings("unchecked")
    void pageAlerts() {
        Page<AlertRecord> page = new Page<>(1, 10);
        page.setTotal(0);
        when(alertRecordMapper.selectPage(any(Page.class), any())).thenReturn(page);

        assertEquals(0, service.pageAlerts(1, 10, "LOW_STOCK", null).getTotal());
        verify(alertRecordMapper).selectPage(any(Page.class), any());
    }
}
