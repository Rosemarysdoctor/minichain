package com.minichain.purchase.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.minichain.common.BizException;
import com.minichain.common.Result;
import com.minichain.purchase.entity.PurchaseOrder;
import com.minichain.purchase.mapper.InboundOrderMapper;
import com.minichain.purchase.mapper.PurchaseOrderItemMapper;
import com.minichain.purchase.mapper.PurchaseOrderMapper;
import com.minichain.purchase.service.PurchaseOrderService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;

import javax.crypto.SecretKey;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * PurchaseOrderController 单元测试
 * 覆盖：DTO 白名单创建、token 身份透传（orgId/userId）、详情归属校验（防 IDOR）
 */
class PurchaseOrderControllerTest {

    private static final String DEFAULT_SECRET = "minichain-dev-secret-change-me-in-production-0123456789";

    @BeforeAll
    static void setupSecret() {
        // JwtTokenVerifier 已移除硬编码默认密钥，测试需显式注入（生产代码禁止硬编码，测试可接受）
        System.setProperty("MINICHAIN_JWT_SECRET", DEFAULT_SECRET);
    }

    private PurchaseOrderService orderService;
    private PurchaseOrderMapper orderMapper;
    private PurchaseOrderItemMapper itemMapper;
    private InboundOrderMapper inboundOrderMapper;
    private PurchaseOrderController controller;

    @BeforeEach
    void setUp() {
        orderService = mock(PurchaseOrderService.class);
        orderMapper = mock(PurchaseOrderMapper.class);
        itemMapper = mock(PurchaseOrderItemMapper.class);
        inboundOrderMapper = mock(InboundOrderMapper.class);
        controller = new PurchaseOrderController(orderService, orderMapper, itemMapper, inboundOrderMapper);
    }

    private static String token(Long userId, Long orgId) {
        SecretKey key = Keys.hmacShaKeyFor(DEFAULT_SECRET.getBytes(StandardCharsets.UTF_8));
        io.jsonwebtoken.JwtBuilder builder = Jwts.builder()
                .subject("tester")
                .claim("userId", userId)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000));
        if (orgId != null) {
            builder.claim("orgId", orgId);
        }
        return builder.signWith(key).compact();
    }

    private static MockHttpServletRequest request(Long userId, Long orgId) {
        MockHttpServletRequest r = new MockHttpServletRequest();
        r.addHeader("Authorization", "Bearer " + token(userId, orgId));
        return r;
    }

    // ================= 创建（DTO 白名单，审计 #14） =================

    @Test
    @DisplayName("create：DTO 白名单映射，orgId 来自 token，服务层收到正确参数")
    void createWhitelist() {
        PurchaseOrderController.CreateRequest body = new PurchaseOrderController.CreateRequest();
        PurchaseOrderController.CreateRequest.OrderForm form = new PurchaseOrderController.CreateRequest.OrderForm();
        form.setSupplierId(9L);
        form.setRemark("急单");
        body.setOrder(form);
        PurchaseOrderController.CreateRequest.ItemForm item = new PurchaseOrderController.CreateRequest.ItemForm();
        item.setSkuId(10L);
        item.setQty(2);
        item.setPrice(new BigDecimal("3.50"));
        body.setItems(List.of(item));
        when(orderService.create(any(), anyList(), any())).thenAnswer(inv -> inv.getArgument(0));

        Result<PurchaseOrder> result = controller.create(body, request(100L, 3L));

        assertEquals(0, result.getCode());
        ArgumentCaptor<PurchaseOrder> orderCaptor = ArgumentCaptor.forClass(PurchaseOrder.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<com.minichain.purchase.entity.PurchaseOrderItem>> itemsCaptor =
                ArgumentCaptor.forClass(List.class);
        verify(orderService).create(orderCaptor.capture(), itemsCaptor.capture(), eq(3L));
        assertEquals(9L, orderCaptor.getValue().getSupplierId());
        assertEquals(3L, orderCaptor.getValue().getOrgId());
        assertEquals(1, itemsCaptor.getValue().size());
        assertEquals(10L, itemsCaptor.getValue().get(0).getSkuId());
    }

    @Test
    @DisplayName("create：body 缺 order/items 也能创建（空集合容错）")
    void createToleratesNullParts() {
        PurchaseOrderController.CreateRequest body = new PurchaseOrderController.CreateRequest();
        when(orderService.create(any(), anyList(), any())).thenAnswer(inv -> inv.getArgument(0));

        Result<PurchaseOrder> result = controller.create(body, request(100L, null));

        assertEquals(0, result.getCode());
        verify(orderService).create(any(), eq(List.of()), isNull());
    }

    // ================= 单据操作：token 身份透传（审计 #6/#7） =================

    @Test
    @DisplayName("submit/approve：orgId 与 userId 均从 token 提取传给服务层")
    void submitApprovePassIdentity() {
        controller.submit(1L, request(100L, 3L));
        verify(orderService).submit(1L, 3L, 100L);

        controller.approve(1L, request(200L, 3L));
        verify(orderService).approve(1L, 3L, 200L);
    }

    @Test
    @DisplayName("placeOrder/cancel/arrive：orgId 透传")
    @SuppressWarnings("unchecked")
    void placeOrderCancelArrive() {
        controller.placeOrder(1L, request(100L, 3L));
        verify(orderService).placeOrder(1L, 3L);

        controller.cancel(1L, request(100L, 3L));
        verify(orderService).cancel(1L, 3L);

        controller.arrive(1L, Map.of("10", 2), request(100L, 3L));
        verify(orderService).arrive(eq(1L), any(Map.class), eq(3L));
    }

    // ================= 查询 =================

    @Test
    @DisplayName("page：按 orgId 过滤查询")
    @SuppressWarnings("unchecked")
    void pageFiltered() {
        Page<PurchaseOrder> page = new Page<>(1, 10);
        page.setTotal(0);
        when(orderMapper.selectPage(any(Page.class), any())).thenReturn(page);

        assertEquals(0, controller.page(1, 10, null, null, request(100L, 3L)).getCode());
        verify(orderMapper).selectPage(any(Page.class), any());
    }

    @Test
    @DisplayName("detail：本组织单据返回 order + items")
    void detailSameOrg() {
        PurchaseOrder o = new PurchaseOrder();
        o.setId(1L);
        o.setOrgId(3L);
        when(orderMapper.selectById(1L)).thenReturn(o);
        when(itemMapper.selectItemView(1L)).thenReturn(List.of(Map.of("skuId", 10)));

        Result<Map<String, Object>> result = controller.detail(1L, request(100L, 3L));

        assertEquals(0, result.getCode());
        assertEquals(o, result.getData().get("order"));
        assertEquals(1, ((List<?>) result.getData().get("items")).size());
    }

    @Test
    @DisplayName("detail：跨组织查看被拒 403（防 IDOR）")
    void detailCrossOrgRejected() {
        PurchaseOrder o = new PurchaseOrder();
        o.setId(1L);
        o.setOrgId(2L);
        when(orderMapper.selectById(1L)).thenReturn(o);

        BizException e = assertThrows(BizException.class,
                () -> controller.detail(1L, request(100L, 3L)));
        assertEquals(403, e.getCode());
    }

    @Test
    @DisplayName("detail：单据不存在抛业务异常")
    void detailNotFound() {
        when(orderMapper.selectById(99L)).thenReturn(null);
        assertThrows(BizException.class, () -> controller.detail(99L, request(100L, 3L)));
    }

    @Test
    @DisplayName("inboundPage：查询入库单分页")
    @SuppressWarnings("unchecked")
    void inboundPage() {
        Page<com.minichain.purchase.entity.InboundOrder> page = new Page<>(1, 10);
        page.setTotal(0);
        when(inboundOrderMapper.selectPage(any(Page.class), any())).thenReturn(page);

        assertEquals(0, controller.inboundPage(1, 10).getCode());
        verify(inboundOrderMapper).selectPage(any(Page.class), any());
    }
}
