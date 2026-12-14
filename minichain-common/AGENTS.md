# AGENTS.md — minichain-common（公共模块）

> 面向 AI 代理的模块规约。本模块是所有下游服务的依赖基础，改动影响面最大，务必谨慎。

## 定位

公共基础模块，被 gateway/user/product/purchase/inventory/report 全部依赖。提供统一返回、异常、状态机、多租户上下文、JWT 验签。

## 目录与职责

| 类 | 职责 |
| --- | --- |
| `Result.java` | 统一响应 `{code,message,data}`，`code=0` 成功 |
| `PageResult.java` | 分页响应 `{total, records}` |
| `BizException.java` | 业务异常，带 `code`（默认 500，可 401/403） |
| `GlobalExceptionHandler.java` | 全局异常转 `Result`，各服务 `@ComponentScan("com.minichain")` 扫描 |
| `StateMachines.java` | 5 类单据状态枚举 + 采购单流转校验 `checkPurchaseTransition` |
| `TenantContext.java` | 从 Authorization 头验签后取 orgId/userId/supplierId/userType/username |
| `JwtTokenVerifier.java` | JWT 验签（签名 + 过期），密钥读 `MINICHAIN_JWT_SECRET` |

## 关键约定

1. **不要引入 Spring Boot 全家桶依赖**：本模块保持轻量，仅 lombok/spring-web(provided)/slf4j/jackson-annotations/jjwt。
2. **`TenantContext` 必须先验签再读 claims**：内部走 `JwtTokenVerifier.parse()`，禁止裸 Base64 解码 payload（会引入租户伪造漏洞）。
3. **orgId 语义**：`null` = 平台超管（看全部）；非 null = 按 orgId 隔离。
4. **异常统一抛 `BizException`**，不要在业务里 catch 吞掉；401/403 用 `new BizException(401, ...)` / `new BizException(403, ...)`。
5. **状态流转走 `StateMachines` 校验**，不要直接 set 状态绕过状态机。

## 改动须知

- 改 `Result` / `GlobalExceptionHandler` 会影响全部服务的响应结构，必须全量编译验证；
- 改 `TenantContext` / `JwtTokenVerifier` 涉及安全信任链，需同步确认网关与各业务服务的调用点；
- 新增公共类优先考虑「纯 JDK、无 Spring 依赖」，保证 gateway（WebFlux）也能复用。
