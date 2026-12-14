package com.minichain.purchase.controller;

import com.minichain.common.BizException;
import com.minichain.common.Result;
import com.minichain.purchase.entity.OrgSupplier;
import com.minichain.purchase.entity.Supplier;
import com.minichain.purchase.mapper.OrgSupplierMapper;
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
 * 老板↔供应商绑定关系测试：超管越权拒绝、重复绑定、参数校验。
 */
class SupplierRelationControllerTest {

    private static final String DEFAULT_SECRET = "minichain-dev-secret-change-me-in-production-0123456789";

    @BeforeAll
    static void setupSecret() {
        // JwtTokenVerifier 已移除硬编码默认密钥，测试需显式注入（生产代码禁止硬编码，测试可接受）
        System.setProperty("MINICHAIN_JWT_SECRET", DEFAULT_SECRET);
    }

    private SupplierMapper supplierMapper;
    private OrgSupplierMapper orgSupplierMapper;
    private SupplierRelationController controller;

    @BeforeEach
    void setUp() {
        supplierMapper = mock(SupplierMapper.class);
        orgSupplierMapper = mock(OrgSupplierMapper.class);
        controller = new SupplierRelationController(supplierMapper, orgSupplierMapper);
    }

    /** orgId 为 null 即平台超管 token（无 orgId claim） */
    private static MockHttpServletRequest request(Long orgId) {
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
    @DisplayName("已绑定列表：老板按 orgId 查询")
    void listAsOwner() {
        when(orgSupplierMapper.listByOrg(1L))
                .thenReturn(List.<Map<String, Object>>of(Map.<String, Object>of("supplierId", 9)));

        Result<List<Map<String, Object>>> r = controller.list(request(1L));
        assertEquals(0, r.getCode());
        assertEquals(1, r.getData().size());
        verify(orgSupplierMapper).listByOrg(1L);
    }

    @Test
    @DisplayName("已绑定列表：超管（无 orgId）被拒绝 403")
    void listAsAdminRejected() {
        BizException e = assertThrows(BizException.class, () -> controller.list(request(null)));
        assertTrue(e.getMessage().contains("仅老板"));
        verifyNoInteractions(orgSupplierMapper);
    }

    @Test
    @DisplayName("供应商池：查询启用供应商")
    void pool() {
        when(supplierMapper.selectList(any())).thenReturn(List.of(new Supplier()));
        Result<List<Supplier>> r = controller.pool();
        assertEquals(0, r.getCode());
        assertEquals(1, r.getData().size());
    }

    @Test
    @DisplayName("绑定成功：写入 orgId/supplierId/status=1")
    void bindSuccess() {
        when(orgSupplierMapper.selectCount(any())).thenReturn(0L);

        Result<Void> r = controller.bind(Map.of("supplierId", 9), request(1L));
        assertEquals(0, r.getCode());
        verify(orgSupplierMapper).insert(argThat((OrgSupplier rel) ->
                rel.getOrgId() != null && rel.getOrgId() == 1L
                        && rel.getSupplierId() != null && rel.getSupplierId() == 9L
                        && Integer.valueOf(1).equals(rel.getStatus())));
    }

    @Test
    @DisplayName("绑定拒绝：supplierId 缺失")
    void bindMissingSupplierId() {
        BizException e = assertThrows(BizException.class,
                () -> controller.bind(new HashMap<>(), request(1L)));
        assertTrue(e.getMessage().contains("supplierId"));
        verify(orgSupplierMapper, never()).insert(any(OrgSupplier.class));
    }

    @Test
    @DisplayName("绑定拒绝：关系已存在")
    void bindDuplicate() {
        when(orgSupplierMapper.selectCount(any())).thenReturn(1L);
        BizException e = assertThrows(BizException.class,
                () -> controller.bind(Map.of("supplierId", 9), request(1L)));
        assertTrue(e.getMessage().contains("已绑定"));
        verify(orgSupplierMapper, never()).insert(any(OrgSupplier.class));
    }

    @Test
    @DisplayName("绑定拒绝：超管无 orgId")
    void bindAsAdminRejected() {
        assertThrows(BizException.class, () -> controller.bind(Map.of("supplierId", 9), request(null)));
        verifyNoInteractions(orgSupplierMapper);
    }

    @Test
    @DisplayName("解绑成功：按 orgId+supplierId 删除")
    void unbindSuccess() {
        Result<Void> r = controller.unbind(Map.of("supplierId", 9), request(1L));
        assertEquals(0, r.getCode());
        verify(orgSupplierMapper).delete(any());
    }

    @Test
    @DisplayName("解绑拒绝：参数缺失 / 超管越权")
    void unbindRejected() {
        assertThrows(BizException.class, () -> controller.unbind(new HashMap<>(), request(1L)));
        assertThrows(BizException.class, () -> controller.unbind(Map.of("supplierId", 9), request(null)));
        verify(orgSupplierMapper, never()).delete(any());
    }
}
