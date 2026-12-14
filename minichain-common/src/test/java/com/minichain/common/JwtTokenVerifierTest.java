package com.minichain.common;

import io.jsonwebtoken.Claims;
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
 * JwtTokenVerifier 安全测试（对应安全审计 #1/#2/#3 修复的验证）
 * 验证：合法 token 通过；伪造/篡改/过期/异密钥 token 一律拒绝。
 */
class JwtTokenVerifierTest {

    /** 测试专用密钥（通过系统属性注入，JwtTokenVerifier 已移除硬编码默认值） */
    private static final String TEST_SECRET = "minichain-dev-secret-change-me-in-production-0123456789";

    @BeforeAll
    static void setupSecret() {
        // 修复后 JwtTokenVerifier 不再回退硬编码密钥，测试需显式注入（生产代码禁止硬编码，测试可接受）
        System.setProperty("MINICHAIN_JWT_SECRET", TEST_SECRET);
    }

    private static SecretKey key(String secret) {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    private String signedToken(String secret, long expireMillis) {
        return signedToken(secret, expireMillis, 1L, 1L);
    }

    private String signedToken(String secret, long expireMillis, Long userId, Long orgId) {
        Date now = new Date();
        io.jsonwebtoken.JwtBuilder builder = Jwts.builder()
                .subject("tester")
                .claim("userId", userId)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expireMillis));
        if (orgId != null) {
            builder.claim("orgId", orgId);
        }
        return builder.signWith(key(secret)).compact();
    }

    @Test
    @DisplayName("合法 token：签名正确且未过期，验签通过并返回 claims")
    void validTokenPasses() {
        String token = signedToken(TEST_SECRET, 60_000, 42L, 7L);
        Claims claims = JwtTokenVerifier.parse("Bearer " + token);
        assertNotNull(claims);
        assertEquals("tester", claims.getSubject());
        assertEquals(42, ((Number) claims.get("userId")).longValue());
        assertEquals(7, ((Number) claims.get("orgId")).longValue());
        assertTrue(JwtTokenVerifier.isValid(token));
    }

    @Test
    @DisplayName("伪造 token：用其他密钥签发，验签拒绝（防离线伪造）")
    void wrongSecretRejected() {
        String forged = signedToken("attacker-controlled-secret-0123456789abcdef", 60_000);
        assertNull(JwtTokenVerifier.parse(forged));
        assertFalse(JwtTokenVerifier.isValid(forged));
    }

    @Test
    @DisplayName("未签名裸 payload token：拒绝（防 Base64 伪造租户身份，审计 #2 回归）")
    void unsignedPayloadRejected() {
        // 手工拼装 header.payload.xxx：payload 声称超管（无 orgId），无有效签名
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"admin\",\"userId\":1}".getBytes(StandardCharsets.UTF_8));
        String forged = header + "." + payload + ".invalidsig";
        assertNull(JwtTokenVerifier.parse(forged));
    }

    @Test
    @DisplayName("篡改 token：替换 payload 但保留原签名，验签拒绝")
    void tamperedPayloadRejected() {
        String token = signedToken(TEST_SECRET, 60_000, 1L, 1L);
        String[] parts = token.split("\\.");
        // 把 payload 换成 admin 身份
        String evilPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"admin\",\"userId\":1}".getBytes(StandardCharsets.UTF_8));
        String tampered = parts[0] + "." + evilPayload + "." + parts[2];
        assertNull(JwtTokenVerifier.parse(tampered));
    }

    @Test
    @DisplayName("过期 token：拒绝（有效期校验生效）")
    void expiredTokenRejected() {
        String expired = signedToken(TEST_SECRET, -3_600_000);
        assertNull(JwtTokenVerifier.parse(expired));
    }

    @Test
    @DisplayName("非法输入：null / 空串 / 非 JWT 字符串均拒绝，不抛异常")
    void malformedInputRejected() {
        assertNull(JwtTokenVerifier.parse(null));
        assertNull(JwtTokenVerifier.parse(""));
        assertNull(JwtTokenVerifier.parse("   "));
        assertNull(JwtTokenVerifier.parse("not-a-jwt"));
        assertNull(JwtTokenVerifier.parse("Bearer "));
        assertNull(JwtTokenVerifier.parse("Bearer abc.def"));
    }

    @Test
    @DisplayName("Bearer 前缀兼容：带与不带前缀均可验签")
    void bearerPrefixCompatible() {
        String token = signedToken(TEST_SECRET, 60_000);
        assertNotNull(JwtTokenVerifier.parse("Bearer " + token));
        assertNotNull(JwtTokenVerifier.parse(token));
    }
}
