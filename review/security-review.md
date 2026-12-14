# 安全评审清单

> 评审认证、权限、多租户、数据访问相关改动前加载。对照逐项打勾。

## 1. 鉴权与身份（JWT）

- [ ] 网关 `AuthGlobalFilter` 使用 `JwtTokenVerifier` **验签 + 验过期**，非仅判空 token。
- [ ] 白名单采用**精确路径匹配**，非 `startsWith` 前缀（防 `/loginXXX` 误放行）。
- [ ] `TenantContext` 先验签再读 claims，禁止裸 Base64 解 payload 提取 orgId/supplierId。
- [ ] JWT 密钥读环境变量 `MINICHAIN_JWT_SECRET`（≥32 字节），禁止硬编码默认值。
- [ ] token 中 `userType`（ADMIN/OWNER/STAFF/SUPPLIER）用于身份区分，供应商端接口从 token 识别供应商身份防伪造。

## 2. 租户 / 供应商隔离

- [ ] 所有业务查询按 `orgId` / `supplierId` 过滤（列表 + 详情 + 导出）。
- [ ] 单据操作（审批/下单/到货/拣货/发货/报损/盘点）**必须**归属校验，防 IDOR。
- [ ] 新增涉及库存/单据的表，实体与数据库都带 `org_id`（/`supplier_id`）列。
- [ ] 跨组织数据不得通过拼单号枚举读取（单号查询同样要校验归属）。

## 3. 权限（RBAC）

- [ ] 敏感操作加 `@RequiresPermission`，`PermissionAspect` 支持 `*` 通配与 `xxx:*` 前缀。
- [ ] 审批/复核人从 token 取，禁止从请求 body「自报家门」。
- [ ] 职责分离：提交人 ≠ 审批人（采购单 creatorId/approverId 校验）。

## 4. 敏感信息与配置

- [ ] 数据库密码走 `${DB_PASSWORD:...}` 占位，禁止明文提交 git。
- [ ] RabbitMQ / Redis 密码同样环境变量化。
- [ ] 生产关闭 `log-impl: StdOutImpl`（防参数化 SQL 明文泄漏）。
- [ ] 密码仅 `PasswordUtil`（BCrypt）存储，`/me` 等接口显式置空密码字段。

## 5. 注入与越权

- [ ] 创建接口用 DTO 白名单，禁止 `convertValue` 直转实体（防 orgId/status/role 注入）。
- [ ] SQL 全参数化，禁止字符串拼接用户输入；动态条件走 `<if>`。
- [ ] 下游服务端口不对外网暴露（或加网关→下游共享密钥头），杜绝绕过网关直连。

## 6. 防护（运行时）

- [ ] 登录/注册有验证码与频率限制（防爆破、防刷库）。
- [ ] admin 首登强制改密；默认口令不入 README/初始化脚本明文。
- [ ] 前端 token 存储策略已评估 XSS 风险（HttpOnly Cookie 或缩短有效期+刷新）。

> 任一条红线未过 = 评审不通过，不得合入。
