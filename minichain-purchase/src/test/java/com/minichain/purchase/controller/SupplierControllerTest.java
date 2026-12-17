package com.minichain.purchase.controller;

import com.minichain.common.Result;
import com.minichain.purchase.entity.InboundOrder;
import com.minichain.purchase.entity.Supplier;
import com.minichain.purchase.mapper.InboundOrderItemMapper;
import com.minichain.purchase.mapper.InboundOrderMapper;
import com.minichain.purchase.mapper.OrgSupplierMapper;
import com.minichain.purchase.mapper.PurchaseOrderItemMapper;
import com.minichain.purchase.mapper.PurchaseOrderMapper;
import com.minichain.purchase.mapper.SupplierMapper;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 供应商端接口测试：供应商列表 / 入库申请 / 对账单。
 * 重点验证 supplierId 只从验签 token 获取，不信任前端 body。
 */
class SupplierControllerTest {

    private static final String DEFAULT_SECRET = "minichain-dev-secret-change-me-in-production-0123456789";

    @BeforeAll
    static void setupSecret() {
        // JwtTokenVerifier 已移除硬编码默认密钥，测试需显式注入（生产代码禁止硬编码，测试可接受）
        System.setProperty("MINICHAIN_JWT_SECRET", DEFAULT_SECRET);
    }

    private PurchaseOrderMapper orderMapper;
    private PurchaseOrderItemMapper orderItemMapper;
    private InboundOrderMapper inboundOrderMapper;
    private InboundOrderItemMapper inboundItemMapper;
    private SupplierMapper supplierMapper;
    private OrgSupplierMapper orgSupplierMapper;
    private SupplierController controller;

    @BeforeEach
    void setUp() {
        orderMapper = mock(PurchaseOrderMapper.class);
        orderItemMapper = mock(PurchaseOrderItemMapper.class);
        inboundOrderMapper = mock(InboundOrderMapper.class);
        inboundItemMapper = mock(InboundOrderItemMapper.class);
        supplierMapper = mock(SupplierMapper.class);
        orgSupplierMapper = mock(OrgSupplierMapper.class);
        controller = new SupplierController(orderMapper, orderItemMapper, inboundOrderMapper,
                inboundItemMapper, supplierMapper, orgSupplierMapper);
    }

    /** 构造带 supplierId 的合法签名 token（与生产验签逻辑使用同一默认密钥） */
    private static MockHttpServletRequest supplierRequest(Long supplierId) {
        SecretKey key = Keys.hmacShaKeyFor(DEFAULT_SECRET.getBytes(StandardCharsets.UTF_8));
        String token = Jwts.builder()
                .subject("supplier1")
                .claim("userId", 9L)
                .claim("supplierId", supplierId)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(key).compact();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }

    @Test
    @DisplayName("供应商列表：查询启用供应商")
    void supplierList() {
        Supplier s = new Supplier();
        s.setSupplierName("义乌小商品厂");
        when(supplierMapper.selectList(any())).thenReturn(List.of(s));

        Result<List<Supplier>> r = controller.supplierList();
        assertEquals(0, r.getCode());
        assertEquals(1, r.getData().size());
        verify(supplierMapper).selectList(any());
    }

    @Test
    @DisplayName("入库申请：supplierId 来自 token，状态 WAIT_RECEIVE，单号自动生成")
    void inboundApply() {
        Result<InboundOrder> r = controller.inboundApply(Map.of("remark", "加急"), supplierRequest(9L));

        assertEquals(0, r.getCode());
        InboundOrder saved = r.getData();
        assertEquals(9L, saved.getSupplierId().longValue());
        assertEquals("WAIT_RECEIVE", saved.getStatus());
        assertEquals("加急", saved.getRemark());
        assertTrue(saved.getInboundNo().startsWith("IN"));
        verify(inboundOrderMapper).insert(argThat((InboundOrder io) ->
                io.getSupplierId() != null && io.getSupplierId() == 9L
                        && "WAIT_RECEIVE".equals(io.getStatus())
                        && "加急".equals(io.getRemark())));
    }

    @Test
    @DisplayName("入库申请：body 无 remark 时 remark 为 null，不抛异常")
    void inboundApplyWithoutRemark() {
        Result<InboundOrder> r = controller.inboundApply(new HashMap<>(), supplierRequest(9L));
        assertEquals(0, r.getCode());
        assertNull(r.getData().getRemark());
        verify(inboundOrderMapper).insert(any(InboundOrder.class));
    }

    @Test
    @DisplayName("入库申请：关联采购单时校验归属，purchaseOrderId 写入入库单")
    void inboundApplyWithPurchaseOrder() {
        com.minichain.purchase.entity.PurchaseOrder po = new com.minichain.purchase.entity.PurchaseOrder();
        po.setId(100L);
        po.setSupplierId(9L);
        po.setStatus("ORDERED");
        when(orderMapper.selectById(100L)).thenReturn(po);

        Result<InboundOrder> r = controller.inboundApply(
                Map.of("purchaseOrderId", 100L), supplierRequest(9L));

        assertEquals(0, r.getCode());
        assertEquals(100L, r.getData().getPurchaseOrderId().longValue());
        verify(inboundOrderMapper).insert(any(InboundOrder.class));
    }

    @Test
    @DisplayName("入库申请：关联他人采购单被拒绝（防越权）")
    void inboundApplyWithOtherSupplierOrder() {
        com.minichain.purchase.entity.PurchaseOrder po = new com.minichain.purchase.entity.PurchaseOrder();
        po.setId(100L);
        po.setSupplierId(999L); // 不是当前供应商 9
        po.setStatus("ORDERED");
        when(orderMapper.selectById(100L)).thenReturn(po);

        assertThrows(com.minichain.common.BizException.class,
                () -> controller.inboundApply(Map.of("purchaseOrderId", 100L), supplierRequest(9L)));
        verify(inboundOrderMapper, never()).insert(any(InboundOrder.class));
    }

    @Test
    @DisplayName("对账单：无日期时 period 显示 起始 ~ 至今，汇总写入行与 summary")
    void statementPageWithoutDates() {
        when(orderMapper.statementSummaryBySupplier(anyString(), anyString(), any()))
                .thenReturn(Map.<String, Object>of("orderCount", 3, "totalAmount", 1000, "settledAmount", 400));
        // 3 单全部完成 -> 已结算
        when(orderMapper.countCompletedBySupplier(anyString(), anyString(), any())).thenReturn(3L);

        Result<Map<String, Object>> r = controller.statementPage(null, null, supplierRequest(9L));

        assertEquals(0, r.getCode());
        Map<String, Object> data = r.getData();
        assertEquals(1, data.get("total"));
        @SuppressWarnings("unchecked")
        Map<String, Object> row = ((List<Map<String, Object>>) data.get("list")).get(0);
        assertEquals("STMT--", row.get("statementNo"));
        assertEquals("起始 ~ 至今", row.get("period"));
        assertEquals(3L, row.get("orderCount"));
        assertEquals(true, row.get("settled"));
        @SuppressWarnings("unchecked")
        Map<String, Object> summary = (Map<String, Object>) data.get("summary");
        assertEquals(1000, summary.get("totalAmount"));
        assertEquals(400, summary.get("settledAmount"));
        verify(orderMapper).statementSummaryBySupplier(eq(""), eq(""), eq(9L));
    }

    @Test
    @DisplayName("对账单：带日期时按日期拼接 statementNo 与 period")
    void statementPageWithDates() {
        when(orderMapper.statementSummaryBySupplier(anyString(), anyString(), any()))
                .thenReturn(Map.<String, Object>of("orderCount", 1, "totalAmount", 88, "settledAmount", 0));
        // 1 单但未完成 -> 待结算
        when(orderMapper.countCompletedBySupplier(anyString(), anyString(), any())).thenReturn(0L);

        Result<Map<String, Object>> r = controller.statementPage("2026-01-01", "2026-01-31", supplierRequest(9L));
        @SuppressWarnings("unchecked")
        Map<String, Object> row = ((List<Map<String, Object>>) r.getData().get("list")).get(0);
        assertEquals("STMT-20260101-20260131", row.get("statementNo"));
        assertEquals("2026-01-01 ~ 2026-01-31", row.get("period"));
        assertEquals(false, row.get("settled"));
        verify(orderMapper).statementSummaryBySupplier(eq("2026-01-01"), eq("2026-01-31"), eq(9L));
    }
}
