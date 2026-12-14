# AGENTS.md — minichain-gateway（API 网关）

> 面向 AI 代理的模块规约。

## 定位

统一入口（8080），静态路由 + 全局鉴权过滤器。基于 Spring Cloud Gateway（WebFlux）。

## 目录与职责

| 类 | 职责 |
| --- | --- |
| `GatewayApplication.java` | 启动类 |
| `filter/AuthGlobalFilter.java` | 全局鉴权：白名单精确放行，其余完整 JWT 验签 |

## 关键约定

1. **WebFlux 技术栈**：本模块**禁止**引入 `spring-boot-starter-web`（会与 gateway 冲突）。鉴权逻辑是响应式的（`Mono<Void>`）。
2. **白名单精确匹配**：`AuthGlobalFilter` 用 `item.equals(path)`，**不要**改成 `startsWith`（会前缀误放行）。
3. **验签复用 common**：走 `JwtTokenVerifier.isValid(authorization)`，不要在本模块重复造 JWT 解析轮子。
4. **路由**：`/api/{服务}/xxx` 经 `StripPrefix=2` 转发为下游 `/xxx`；新增服务要在 `application.yml` 加静态路由，升级 Nacos 后改 `lb://`。
5. **新增公开接口**：登录/注册类免鉴权接口，必须显式加入 `WHITELIST` 白名单，否则会被 401 拦截。

## 改动须知

- 改过滤器顺序：`getOrder()` 返回 -100，保证鉴权在路由转发之前；
- 新增路由注意 StripPrefix 与下游 `@RequestMapping` 前缀对齐（参考「已知坑 #8」）。
