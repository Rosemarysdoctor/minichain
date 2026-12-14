---
description: 后端 Java / Spring Cloud 微服务开发规约。修改后端代码时按需加载。
globs: "**/*.java,**/*.xml,**/*.yml"
---

# 后端开发规约

## 模块与端口
| 模块 | 端口 | 职责 |
| --- | --- | --- |
| minichain-common | — | 统一返回/异常/状态机/租户上下文/JWT 验签 |
| minichain-gateway | 8080 | 静态路由 + 鉴权（WebFlux，禁引 web starter） |
| minichain-user | 8101 | JWT 登录、RBAC、注册 |
| minichain-product | 8102 | 类目、SKU（按 orgId 隔离） |
| minichain-purchase | 8103 | 采购状态机、供应商关系、本地消息防丢单 |
| minichain-inventory | 8104 | WMS：入库/出库/盘点/报损/预警 |
| minichain-report | 8105 | 报表、大屏、供货统计 |

## 关键约束
1. `@ComponentScan("com.minichain")` 不能删（否则 GlobalExceptionHandler 失效）。
2. 网关是 WebFlux，禁止 `spring-boot-starter-web`。
3. 新服务端口从 8106 起递增；新模块需在根 pom `<modules>` + 网关路由 + README 三处登记。
4. MyBatis 注解 SQL 动态日期过滤用 `<script>` + `<if test>`，禁止传空串给 `DATE()`。
5. 编译 jar 前先停对应服务进程（避免文件占用）。

## 安全
- 单据操作沿用 `mustGetOwned` / `checkOwnership` 归属校验模式。
- 审批人/复核人身份从 token 取，不信任请求体。
- 采购单职责分离：审批人 != 提交人（`creator_id`/`approver_id`）。
