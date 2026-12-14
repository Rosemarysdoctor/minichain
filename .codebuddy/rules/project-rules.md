---
description: 小商品供应链项目全局规约（始终生效）。AI 代理修改代码前必读。
globs: "**/*"
alwaysApply: true
---

# 项目全局规约

## 技术栈（以这里为准）
- JDK 21（编译目标 17）· Spring Boot 3.2.12 · Spring Cloud 2023.0.1 · MyBatis-Plus 3.5.7 · mybatis-spring 3.0.4（必须显式锁定）
- 前端 Vue 3 + Vite + JavaScript（不用 TypeScript）· Element Plus（admin/supplier）· Vant 4（pda）

## 代码约定
1. 所有 Controller 返回 `com.minichain.common.Result`，分页返回 `PageResult`；成功 `code=0`，业务失败抛 `BizException`（401/403 用 `new BizException(code, msg)`）。
2. 实体统一 `id`(Long 雪花) + `createTime`/`updateTime`，MyBatis-Plus `@TableName`/`@TableId(type=ASSIGN_ID)`。
3. 数据库访问只允许 MyBatis-Plus `BaseMapper` + `Wrappers.lambdaQuery()`，禁止直连 JDBC、禁止第二种 ORM。
4. 变量命名 camelCase（`userId`/`skuId`），禁止 `user_id`/`uid` 混用。
5. 单据状态流转必须走 `StateMachines` 校验，禁止直接 set 状态。

## 安全红线（必守）
- 密码只走 `PasswordUtil`（BCrypt），禁止明文。
- JWT 验签统一走 `common` 的 `JwtTokenVerifier`/`TenantContext`，密钥读环境变量 `MINICHAIN_JWT_SECRET`，禁止硬编码、禁止裸 Base64 解 payload。
- 数据库密码/密钥走环境变量占位（`${DB_PASSWORD:...}`），禁止明文提交。
- 所有业务查询按 `orgId`/`supplierId` 过滤，单据操作（审批/下单/拣货/发货/报损/盘点）必须做归属校验防 IDOR。
- 创建接口用 DTO 白名单，禁止 `ObjectMapper().convertValue` 把请求 Map 直转实体。

## 工作流程约束
1. 不擅自上传 GitHub，只在用户明确要求后 `git push`；默认只本地 `git commit`。
2. 权限不够先提问，不反复重试或绕过。
3. 先解释原因再给解决办法。
