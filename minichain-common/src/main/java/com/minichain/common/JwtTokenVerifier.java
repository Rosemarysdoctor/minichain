package com.minichain.common;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * JWT 验签工具（下沉到 common，供网关与各业务服务共用）。
 * <p>
 * 修复要点（对应安全审计 #1/#2/#3）：
 * 1. 只做签名 + 过期时间校验，不再信任未验签的 payload；
 * 2. 密钥统一从环境变量 MINICHAIN_JWT_SECRET 读取，<b>不设硬编码默认值</b>；
 * 3. 解析失败 / 过期 / 签名不合法一律返回 null，调用方据此拒绝请求（401）。
 * <p>
 * 纯 JDK + jjwt 实现，无 Spring 依赖，可被 WebFlux 网关与 Servlet 业务服务共用。
 * <p>
 * <b>安全修复（2026-12-14）</b>：删除原硬编码的 DEFAULT_SECRET，避免「未注入环境变量时回退
 * 公开密钥、可被离线伪造 token」的漏洞（对应安全扫描报告的 P0 高危项）。现在：
 * <ul>
 *   <li>未注入 MINICHAIN_JWT_SECRET 时，resolveSecret 直接抛出 IllegalStateException（fail-fast）；</li>
 *   <li>密钥长度 < 32 字节时同样拒绝，防止弱密钥；</li>
 *   <li>本地开发请在启动脚本（start.bat / start-backend.sh）注入本地专用密钥，而非硬编码进源码。</li>
 * </ul>
 */
public final class JwtTokenVerifier {

    /** 密钥最短长度（字节），对应 HS256 的最低安全强度 */
    private static final int MIN_SECRET_LENGTH = 32;

    private static final String SECRET_ENV_KEY = "MINICHAIN_JWT_SECRET";

    private JwtTokenVerifier() {
    }

    /**
     * 解析密钥：只从环境变量 / JVM 启动参数读取，未注入即抛异常，绝不回退到硬编码值。
     */
    private static String resolveSecret() {
        String secret = System.getenv(SECRET_ENV_KEY);
        if (secret == null || secret.isBlank()) {
            // 也兼容 JVM 启动参数 -DMINICHAIN_JWT_SECRET=xxx
            secret = System.getProperty(SECRET_ENV_KEY);
        }
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "未配置 JWT 密钥：请通过环境变量 " + SECRET_ENV_KEY
                            + "（或 -D" + SECRET_ENV_KEY + "）注入至少 " + MIN_SECRET_LENGTH
                            + " 字节的随机密钥，本地开发请参考 start.bat / scripts/start-backend.sh");
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_LENGTH) {
            throw new IllegalStateException(
                    "JWT 密钥过短：MINICHAIN_JWT_SECRET 长度必须 >= " + MIN_SECRET_LENGTH + " 字节");
        }
        return secret;
    }

    private static SecretKey key() {
        return Keys.hmacShaKeyFor(resolveSecret().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 从 Authorization 头（Bearer xxx）解析并验签 token。
     *
     * @param authorization 原始 Authorization 头，可能带 "Bearer " 前缀
     * @return 验签通过返回 Claims，否则返回 null
     */
    public static Claims parse(String authorization) {
        if (authorization == null || authorization.isBlank()) {
            return null;
        }
        String token = authorization.startsWith("Bearer ")
                ? authorization.substring(7).trim() : authorization.trim();
        if (token.isBlank()) {
            return null;
        }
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

    /**
     * 校验 token 是否合法（签名 + 过期），供网关在转发前快速判断。
     */
    public static boolean isValid(String authorization) {
        return parse(authorization) != null;
    }
}
