package com.minichain.user.util;

import com.minichain.user.config.JwtConfig;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 工具类（jjwt 0.12.x API）
 * <p>
 * 作为 Spring 组件注入使用，密钥与有效期来自 JwtConfig（环境变量驱动）。
 */
@Component
public class JwtUtil {

    private final JwtConfig jwtConfig;

    public JwtUtil(JwtConfig jwtConfig) {
        this.jwtConfig = jwtConfig;
    }

    private SecretKey key() {
        return Keys.hmacShaKeyFor(jwtConfig.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 生成 token
     */
    public String generateToken(Long userId, String username) {
        return generateToken(userId, username, null, null, null);
    }

    /**
     * 生成 token（携带 orgId，用于多租户数据隔离）
     */
    public String generateToken(Long userId, String username, Long orgId) {
        return generateToken(userId, username, orgId, null, null);
    }

    /**
     * 生成 token（携带 orgId / supplierId / userType）
     */
    public String generateToken(Long userId, String username, Long orgId, Long supplierId, String userType) {
        Date now = new Date();
        Date expire = new Date(now.getTime() + jwtConfig.getExpireHours() * 3600_000L);
        io.jsonwebtoken.JwtBuilder builder = Jwts.builder()
                .subject(username)
                .claim("userId", userId)
                .issuedAt(now)
                .expiration(expire);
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

    /**
     * 解析 token，非法 / 过期返回 null
     */
    public Claims parseToken(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(key())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (Exception e) {
            return null;
        }
    }

    /** 从 token 中取 userId，解析失败返回 null */
    public Long getUserId(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        Claims claims = parseToken(token);
        if (claims == null) {
            return null;
        }
        Object v = claims.get("userId");
        return v == null ? null : Long.valueOf(v.toString());
    }

    /** 从 token 中取 orgId，解析失败返回 null（平台超管无 orgId） */
    public Long getOrgId(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        Claims claims = parseToken(token);
        if (claims == null) {
            return null;
        }
        Object v = claims.get("orgId");
        return v == null ? null : Long.valueOf(v.toString());
    }
}
