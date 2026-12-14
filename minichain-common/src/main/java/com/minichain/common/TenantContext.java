package com.minichain.common;

import io.jsonwebtoken.Claims;

/**
 * 租户上下文工具：从 JWT token 中解析当前登录用户的 orgId / userId / supplierId。
 * <p>
 * 修复要点（对应安全审计 #2）：本工具改为通过 {@link JwtTokenVerifier} 先验签、
 * 再读取 claims，杜绝"裸读 Base64 payload 伪造租户身份"的漏洞。签名或过期校验
 * 不通过时返回 null，业务侧应据此拒绝请求或按未认证处理。
 * <p>
 * orgId 为 null 表示平台超管（admin），可查看全部数据；否则按 orgId 隔离。
 * 仅依赖 JDK + jjwt（由 common 提供），供所有业务模块直接使用。
 */
public final class TenantContext {

    private TenantContext() {
    }

    /**
     * 从 Authorization 头（Bearer xxx）解析并验签 token，返回 claims。
     * 验签失败 / 过期 / 非法均返回 null。
     */
    public static Claims verify(String authorization) {
        return JwtTokenVerifier.parse(authorization);
    }

    /**
     * 从 Authorization 头解析 orgId；无 token / 验签失败 / 无 orgId 返回 null
     */
    public static Long getOrgId(String authorization) {
        Claims claims = verify(authorization);
        if (claims == null) {
            return null;
        }
        return toLong(claims.get("orgId"));
    }

    /**
     * 从 Authorization 头解析 userId
     */
    public static Long getUserId(String authorization) {
        Claims claims = verify(authorization);
        if (claims == null) {
            return null;
        }
        return toLong(claims.get("userId"));
    }

    /**
     * 从 Authorization 头解析 supplierId（供应商账号才有）
     */
    public static Long getSupplierId(String authorization) {
        Claims claims = verify(authorization);
        if (claims == null) {
            return null;
        }
        return toLong(claims.get("supplierId"));
    }

    /**
     * 从 Authorization 头解析 userType（ADMIN/OWNER/STAFF/SUPPLIER）
     */
    public static String getUserType(String authorization) {
        Claims claims = verify(authorization);
        if (claims == null) {
            return null;
        }
        Object v = claims.get("userType");
        return v == null ? null : v.toString();
    }

    /**
     * 从 Authorization 头解析登录用户名（subject）
     */
    public static String getUsername(String authorization) {
        Claims claims = verify(authorization);
        if (claims == null) {
            return null;
        }
        return claims.getSubject();
    }

    private static Long toLong(Object v) {
        if (v == null) {
            return null;
        }
        try {
            return Long.valueOf(v.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
