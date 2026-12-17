package com.minichain.purchase.controller;

import com.minichain.common.BizException;
import com.minichain.common.Result;
import com.minichain.purchase.entity.InboundOrder;
import com.minichain.purchase.entity.InboundOrderItem;
import com.minichain.purchase.entity.PurchaseOrder;
import com.minichain.purchase.entity.PurchaseOrderItem;
import com.minichain.purchase.mapper.InboundOrderItemMapper;
import com.minichain.purchase.mapper.InboundOrderMapper;
import com.minichain.purchase.mapper.PurchaseOrderItemMapper;
import com.minichain.purchase.mapper.PurchaseOrderMapper;
import com.minichain.purchase.service.InventorySyncService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 商户端入库单管理测试：待收货列表、确认收货推进采购单状态。
 */
class InboundControllerTest {

    private static final String DEFAULT_SECRET = "minichain-dev-secret-change-me-in-production-0123456789";

    @BeforeAll
    static void setupSecret() {
        System.setProperty("MINICHAIN_JWT_SECRET", DEFAULT_SECRET);
    }

    private InboundOrderMapper inboundOrderMapper;
    private InboundOrderItemMapper inboundItemMapper;
    private PurchaseOrderMapper orderMapper;
    private PurchaseOrderItemMapper itemMapper;
    private InventorySyncService inventorySyncService;
    private InboundController controller;

    @BeforeEach
    void setUp() {
        inboundOrderMapper = mock(InboundOrderMapper.class);
        inboundItemMapper = mock(InboundOrderItemMapper.class);
        orderMapper = mock(PurchaseOrderMapper.class);
        itemMapper = mock(PurchaseOrderItemMapper.class);
        inventorySyncService = mock(InventorySyncService.class);
        controller = new InboundController(inboundOrderMapper, inboundItemMapper, orderMapper,
                itemMapper, inventorySyncService);
    }

    private static MockHttpServletRequest bossRequest(Long orgId) {
        SecretKey key = Keys.hmacShaKeyFor(DEFAULT_SECRET.getBytes(StandardCharsets.UTF_8));
        io.jsonwebtoken.JwtBuilder builder = Jwts.builder()
                .subject("boss")
                .claim("userId", 1L)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000));
        if (orgId != null) {
            builder.claim("orgId", orgId);
        }
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + builder.signWith(key).compact());
        return req;
    }

    @Test
    @DisplayName("待收货列表：按组织返回待收货入库单")
    void pending() {
        when(inboundOrderMapper.listPendingByOrg(1L))
                .thenReturn(List.of(Map.of("inboundNo", "IN1")));

        Result<List<Map<String, Object>>> r = controller.pending(bossRequest(1L));
        assertEquals(0, r.getCode());
        assertEquals(1, r.getData().size());
        verify(inboundOrderMapper).listPendingByOrg(1L);
    }

    @Test
    @DisplayName("确认收货：入库单 FINISHED，采购单推进到 COMPLETED")
    void confirm() {
        InboundOrder inbound = new InboundOrder();
        inbound.setId(10L);
        inbound.setPurchaseOrderId(100L);
        inbound.setStatus("WAIT_RECEIVE");
        when(inboundOrderMapper.selectById(10L)).thenReturn(inbound);
        when(inboundItemMapper.selectList(any())).thenReturn(List.of());
        when(itemMapper.selectList(any())).thenReturn(List.of());

        PurchaseOrder po = new PurchaseOrder();
        po.setId(100L);
        po.setOrgId(1L);
        po.setStatus("ORDERED");
        when(orderMapper.selectById(100L)).thenReturn(po);

        Result<Void> r = controller.confirm(10L, bossRequest(1L));

        assertEquals(0, r.getCode());
        verify(inboundOrderMapper).updateById(argThat((InboundOrder io) -> "FINISHED".equals(io.getStatus())));
        verify(orderMapper).updateById(argThat((PurchaseOrder p) -> "COMPLETED".equals(p.getStatus())));
    }

    @Test
    @DisplayName("确认收货：跨组织入库单被拒绝 403")
    void confirmCrossOrgRejected() {
        InboundOrder inbound = new InboundOrder();
        inbound.setId(10L);
        inbound.setPurchaseOrderId(100L);
        inbound.setStatus("WAIT_RECEIVE");
        when(inboundOrderMapper.selectById(10L)).thenReturn(inbound);

        PurchaseOrder po = new PurchaseOrder();
        po.setId(100L);
        po.setOrgId(2L); // 属于 org 2
        po.setStatus("ORDERED");
        when(orderMapper.selectById(100L)).thenReturn(po);

        BizException e = assertThrows(BizException.class, () -> controller.confirm(10L, bossRequest(1L)));
        assertEquals(403, e.getCode());
        verify(inboundOrderMapper, never()).updateById(any(InboundOrder.class));
    }

    @Test
    @DisplayName("确认收货：有入库明细时累加采购单明细 arrivedQty 并推进 COMPLETED")
    void confirmAccumulatesArrivedQty() {
        InboundOrder inbound = new InboundOrder();
        inbound.setId(10L);
        inbound.setPurchaseOrderId(100L);
        inbound.setStatus("WAIT_RECEIVE");
        when(inboundOrderMapper.selectById(10L)).thenReturn(inbound);

        // 入库明细：SKU 2001 应入 4 件
        InboundOrderItem ii = new InboundOrderItem();
        ii.setInboundOrderId(10L);
        ii.setSkuId(2001L);
        ii.setQty(4);
        when(inboundItemMapper.selectList(any())).thenReturn(List.of(ii));

        // 采购单明细：SKU 2001 订购 4 件，已到 0
        PurchaseOrderItem pi = new PurchaseOrderItem();
        pi.setOrderId(100L);
        pi.setSkuId(2001L);
        pi.setQty(4);
        pi.setArrivedQty(0);
        when(itemMapper.selectList(any())).thenReturn(List.of(pi));

        PurchaseOrder po = new PurchaseOrder();
        po.setId(100L);
        po.setOrgId(1L);
        po.setStatus("ORDERED");
        when(orderMapper.selectById(100L)).thenReturn(po);

        Result<Void> r = controller.confirm(10L, bossRequest(1L));

        assertEquals(0, r.getCode());
        // arrivedQty 累加为 4
        verify(itemMapper).updateById(argThat((PurchaseOrderItem p) ->
                p.getArrivedQty() != null && p.getArrivedQty() == 4));
        // 全部到货 -> COMPLETED
        verify(orderMapper).updateById(argThat((PurchaseOrder p) -> "COMPLETED".equals(p.getStatus())));
    }
}
