package com.minichain.common;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 租户上下文工具：从 JWT token 中解析当前登录用户的 orgId / userId。
 * <p>
 * 说明：这里仅读取 JWT 的 payload 明文（Base64 解码），不做签名校验——
 * 签名校验由登录签发与网关负责；本工具用于业务侧数据隔离，读取 orgId 做查询过滤。
 * <p>
 * orgId 为 null 表示平台超管（admin），可查看全部数据；否则按 orgId 隔离。
 * 仅依赖 JDK，不引入 jackson/jjwt，供所有业务模块（依赖 common）直接使用。
 */
public final class TenantContext {

    private TenantContext() {
    }

    /**
     * 从 Authorization 头（Bearer xxx）解析 orgId；无 token 或解析失败返回 null
     */
    public static Long getOrgId(String authorization) {
        return getLongClaim(authorization, "orgId");
    }

    /**
     * 从 Authorization 头解析 userId
     */
    public static Long getUserId(String authorization) {
        return getLongClaim(authorization, "userId");
    }

    /**
     * 从 Authorization 头解析 supplierId（供应商账号才有）
     */
    public static Long getSupplierId(String authorization) {
        return getLongClaim(authorization, "supplierId");
    }

    private static Long getLongClaim(String authorization, String key) {
        String payload = payloadJson(authorization);
        if (payload == null) {
            return null;
        }
        // 简单解析 "key":<数字>，兼容 "key":123 与 "key":"123"
        int idx = payload.indexOf("\"" + key + "\"");
        if (idx < 0) {
            return null;
        }
        int colon = payload.indexOf(':', idx);
        if (colon < 0) {
            return null;
        }
        int start = colon + 1;
        // 跳过空白
        while (start < payload.length() && (payload.charAt(start) == ' ' || payload.charAt(start) == '\t')) {
            start++;
        }
        if (start >= payload.length()) {
            return null;
        }
        // 可能是字符串 "123" 或数字 123
        boolean quoted = payload.charAt(start) == '"';
        if (quoted) {
            start++;
        }
        int end = start;
        while (end < payload.length() && Character.isDigit(payload.charAt(end))) {
            end++;
        }
        if (end == start) {
            return null;
        }
        try {
            return Long.valueOf(payload.substring(start, end));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String payloadJson(String authorization) {
        if (authorization == null || authorization.isBlank()) {
            return null;
        }
        String token = authorization.startsWith("Bearer ")
                ? authorization.substring(7).trim() : authorization.trim();
        String[] parts = token.split("\\.");
        if (parts.length < 2) {
            return null;
        }
        try {
            byte[] payload = Base64.getUrlDecoder().decode(parts[1]);
            return new String(payload, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }
}
