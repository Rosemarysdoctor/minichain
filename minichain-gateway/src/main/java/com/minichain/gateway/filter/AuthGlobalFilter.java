package com.minichain.gateway.filter;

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
 * 1. 白名单（登录接口）直接放行；
 * 2. 其余请求校验 Authorization 请求头非空，否则返回 401。
 * <p>
 * TODO 扩展点：当前仅做 token 非空校验，生产环境应替换为完整 JWT 签名校验 +
 * 过期时间校验 + 用户状态校验（可复用 minichain-user 的 JwtUtil 逻辑）。
 */
@Component
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    /** 白名单路径（无需登录即可访问） */
    private static final List<String> WHITELIST = List.of("/api/user/login", "/api/user/register");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        // 白名单放行
        if (WHITELIST.stream().anyMatch(path::startsWith)) {
            return chain.filter(exchange);
        }

        // 校验 Authorization 头是否存在且非空
        String token = exchange.getRequest().getHeaders().getFirst("Authorization");
        if (token == null || token.isBlank()) {
            return unauthorized(exchange, "未登录或缺少 Authorization 请求头");
        }

        // TODO 完整 JWT 校验：解析签名、校验 exp、校验用户状态
        return chain.filter(exchange);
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
