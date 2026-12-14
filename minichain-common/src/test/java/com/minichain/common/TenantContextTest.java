package com.minichain.common;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TenantContext 租户隔离测试
 * 重点回归：伪造的未验签 payload 不得再被信任（安全审计 #2）。
 */
class TenantContextTest {

    /** 测试专用密钥（通过系统属性注入，JwtTokenVerifier 已移除硬编码默认值） */
    private static final String TEST_SECRET = "minichain-dev-secret-change-me-in-production-0123456789";

    @BeforeAll
    static void setupSecret() {
        System.setProperty("MINICHAIN_JWT_SECRET", TEST_SECRET);
    }

    private static SecretKey key() {
        return Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
    }

    private String token(Long userId, Long orgId, Long supplierId, String userType) {
        io.jsonwebtoken.JwtBuilder builder = Jwts.builder()
                .subject("tester")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000));
        if (userId != null) {
            builder.claim("userId", userId);
        }
        if (orgId != null) {
            builder.claim("orgId", orgId);
        }
        if (supplierId != null) {
            builder.claim("supplierId", supplierId);
        }
        if (userType != null) {
            builder.claim("userType", userType);
        }
        return builder.signWith(key()).compact();
    }

    @Test
    @DisplayName("正常解析：orgId / userId / supplierId / userType / username 正确提取")
    void extractAllClaims() {
        String t = token(10L, 3L, 99L, "SUPPLIER");
        assertEquals(3L, TenantContext.getOrgId(t));
        assertEquals(10L, TenantContext.getUserId(t));
        assertEquals(99L, TenantContext.getSupplierId(t));
        assertEquals("SUPPLIER", TenantContext.getUserType(t));
        assertEquals("tester", TenantContext.getUsername(t));
    }

    @Test
    @DisplayName("超管语义：token 无 orgId 时返回 null（表示平台超管）")
    void superAdminHasNullOrgId() {
        String t = token(1L, null, null, "ADMIN");
        assertNull(TenantContext.getOrgId(t));
        assertEquals(1L, TenantContext.getUserId(t));
    }

    @Test
    @DisplayName("安全回归 #2：伪造 unsigned payload 声称任意 orgId，解析结果为 null（身份不被采信）")
    void forgedPayloadNotTrusted() {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        // 攻击者伪造：声称自己属于 orgId=1 的租户
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"userId\":1,\"orgId\":1}".getBytes(StandardCharsets.UTF_8));
        String forged = header + "." + payload + ".fakesig";

        assertNull(TenantContext.getOrgId(forged));
        assertNull(TenantContext.getUserId(forged));
        assertNull(TenantContext.getSupplierId(forged));
    }

    @Test
    @DisplayName("安全回归：异密钥签发的 token 不采信")
    void foreignSignedTokenNotTrusted() {
        SecretKey evil = Keys.hmacShaKeyFor("evil-secret-01234567890123456789012".getBytes(StandardCharsets.UTF_8));
        String t = Jwts.builder().subject("evil").claim("orgId", 1L)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(evil).compact();
        assertNull(TenantContext.getOrgId(t));
    }

    @Test
    @DisplayName("非法输入：null / 空串 / 垃圾 token 一律返回 null")
    void invalidInputReturnsNull() {
        assertNull(TenantContext.getOrgId(null));
        assertNull(TenantContext.getOrgId(""));
        assertNull(TenantContext.getOrgId("Bearer garbage"));
        assertNull(TenantContext.getUserId(null));
        assertNull(TenantContext.getSupplierId(null));
    }

    @Test
    @DisplayName("Bearer 前缀：带前缀正常解析")
    void bearerPrefixWorks() {
        String t = token(10L, 3L, null, "OWNER");
        assertEquals(3L, TenantContext.getOrgId("Bearer " + t));
    }
}
