package com.minichain.user.util;

import com.minichain.user.config.JwtConfig;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JwtUtil 单元测试：签发 / 解析 / 过期 / 防伪造
 */
class JwtUtilTest {

    private static final String TEST_SECRET = "test-secret-key-0123456789012345678901234567890";

    private JwtConfig config;
    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        config = new JwtConfig();
        config.setSecret(TEST_SECRET);
        config.setExpireHours(24);
        jwtUtil = new JwtUtil(config);
    }

    @Test
    @DisplayName("签发-解析闭环：claims（userId/orgId/supplierId/userType）完整保留")
    void generateAndParse() {
        String token = jwtUtil.generateToken(10L, "boss", 3L, null, "OWNER");
        Claims claims = jwtUtil.parseToken(token);

        assertNotNull(claims);
        assertEquals("boss", claims.getSubject());
        assertEquals(10L, jwtUtil.getUserId(token));
        assertEquals(3L, jwtUtil.getOrgId(token));
        assertEquals("OWNER", claims.get("userType"));
        // 有效期约 24 小时
        long ttl = claims.getExpiration().getTime() - claims.getIssuedAt().getTime();
        assertEquals(24 * 3600_000L, ttl);
    }

    @Test
    @DisplayName("超管 token：orgId 缺省时 getOrgId 返回 null 而不是报错")
    void adminTokenWithoutOrg() {
        String token = jwtUtil.generateToken(1L, "admin", null, null, "ADMIN");
        assertNull(jwtUtil.getOrgId(token));
        assertEquals(1L, jwtUtil.getUserId(token));
    }

    @Test
    @DisplayName("供应商 token：supplierId 写入并可读回")
    void supplierToken() {
        String token = jwtUtil.generateToken(20L, "supplier1", null, 99L, "SUPPLIER");
        Claims claims = jwtUtil.parseToken(token);
        assertEquals(99L, ((Number) claims.get("supplierId")).longValue());
    }

    @Test
    @DisplayName("过期 token：parseToken 返回 null（有效期强制生效）")
    void expiredTokenRejected() {
        config.setExpireHours(-1); // 签发即过期
        String token = jwtUtil.generateToken(10L, "boss", 3L, null, "OWNER");
        assertNull(jwtUtil.parseToken(token));
        assertNull(jwtUtil.getUserId(token));
    }

    @Test
    @DisplayName("异密钥伪造：用别的密钥签发的 token 被拒绝")
    void foreignSecretRejected() {
        SecretKey evil = Keys.hmacShaKeyFor("evil-secret-012345678901234567890123456".getBytes(StandardCharsets.UTF_8));
        String forged = Jwts.builder().subject("admin").claim("userId", 1L)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(evil).compact();
        assertNull(jwtUtil.parseToken(forged));
    }

    @Test
    @DisplayName("非法输入：null / 空串 / 垃圾串返回 null，不抛异常")
    void invalidInput() {
        assertNull(jwtUtil.parseToken(null));
        assertNull(jwtUtil.parseToken(""));
        assertNull(jwtUtil.parseToken("abc.def.ghi"));
        assertNull(jwtUtil.getUserId(null));
        assertNull(jwtUtil.getOrgId(null));
    }
}
