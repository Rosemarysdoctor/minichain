package com.minichain.gateway.filter;

import com.minichain.common.JwtTokenVerifier;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 全局鉴权过滤器：
 * 1. 白名单（登录/注册接口）直接放行；
 * 2. 其余请求校验 Authorization 头的 JWT 签名与过期时间，失败返回 401。
 * <p>
 * 修复要点（对应安全审计 #1/#13）：
 * - 由"仅校验 token 非空"升级为完整验签（复用 common 的 JwtTokenVerifier）；
 * - 白名单由 startsWith 前缀匹配改为精确路径匹配，杜绝
 *   /api/user/loginXXX 之类的前缀误放行。
 */
@Component
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    /** 白名单路径（无需登录即可访问），精确匹配 */
    private static final List<String> WHITELIST = List.of(
            "/api/user/login",
            "/api/user/register",
            "/api/user/supplier/register");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        // 白名单精确放行
        if (isWhitelisted(path)) {
            return chain.filter(exchange);
        }

        // 完整 JWT 验签（签名 + 过期）
        String authorization = exchange.getRequest().getHeaders().getFirst("Authorization");
        if (!JwtTokenVerifier.isValid(authorization)) {
            return unauthorized(exchange, "未登录或 token 无效");
        }

        return chain.filter(exchange);
    }

    /**
     * 白名单精确匹配：仅当路径与白名单条目完全一致时放行。
     */
    private boolean isWhitelisted(String path) {
        if (path == null) {
            return false;
        }
        for (String item : WHITELIST) {
            if (item.equals(path)) {
                return true;
            }
        }
        return false;
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"code\":401,\"message\":\"" + message + "\",\"data\":null}";
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        // 越小越先执行，鉴权放在路由转发之前
        return -100;
    }
}
