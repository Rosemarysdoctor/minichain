# 代码评审规范

> 通用工程规范 + 后端 / 前端 / SQL 三层规范。评审或修改代码前加载。

## 一、通用工程规范

### 1. 命名与结构
- 包名 `com.minichain.<module>.<layer>`，层次固定：`controller / service / mapper / entity / config / aspect / dto`。
- 类名：Controller 以 `Controller` 结尾、Service 以 `Service` 结尾、Mapper 以 `Mapper` 结尾、实体以业务名词命名（`PurchaseOrder`）。
- 变量 camelCase（`userId`/`skuId`/`orgId`），禁止 `user_id`/`uid` 混用、禁止魔法数字散落（常量上提）。

### 2. 返回值与异常
- 所有 Controller 返回 `Result`（分页用 `PageResult`），成功 `code=0`，不裸抛 `RuntimeException`。
- 业务失败统一抛 `com.minichain.common.BizException`；401/403 用 `new BizException(code, msg)` 区分语义。
- 不吞异常（禁止空 `catch`），记录日志时带关键业务字段（单号、skuId、orgId）。

### 3. 数据访问
- 仅允许 MyBatis-Plus `BaseMapper` + `Wrappers.lambdaQuery()`；禁止直连 JDBC、禁止引入第二套 ORM。
- 动态条件用 `<script>` + `<if>` 写，禁止空字符串/空日期直接拼 SQL（历史坑：`DATE(x) >= ''` 报错）。
- 写操作必带 `@Transactional`；批量更新注意行级影响数校验。

### 4. 状态机
- 单据状态流转**必须**经 `StateMachines.checkXxxTransition` 校验，禁止在 service 里直接 `setStatus`。
- 新增单据类型时同步在 `StateMachines` 补状态集与合法迁移，并在 `review/checklist.md` 登记。

### 5. 实体约定
- 统一 `id`(Long 雪花) + `createTime`/`updateTime`，`@TableId(type = ASSIGN_ID)`。
- 涉及租户/供应商的表必须带 `orgId`/`supplierId` 字段（数据库列 + 实体映射双对齐）。

---

## 二、后端分层规范（Spring Boot 微服务）

### Controller 层
- 职责：参数校验、鉴权/租户上下文取值、调用 service、组装返回。**不写业务逻辑**。
- 租户取值统一 `TenantContext.getOrgId(authorization)`，再传给 service；单据操作必须做归属校验。
- 创建接口用 DTO 白名单赋值，禁止 `ObjectMapper().convertValue` 把请求 Map 直转实体（防 orgId/status 注入）。

### Service 层
- 职责：业务编排、事务边界、状态机校验、分布式锁。
- 跨服务单据操作（审批/下单/拣货/发货/报损/盘点）内部必须二次归属校验（防绕过 Controller）。
- 涉及库存变更的写操作必须用 `LockUtil` 分布式锁保护，`try/finally` 释放。

### Mapper / Entity 层
- 实体字段与数据库列一一映射，新增列必须同步改实体 + 迁移脚本。
- 敏感字段（密码、密钥）禁止在日志/序列化中出现。

---

## 三、前端规范（Vue 3 + Vite + JavaScript）

- 三端（web-admin 5173 / web-supplier 5174 / web-pda 5175）独立工程，**不共用组件**（各自诉求不同）。
- 组件库：admin/supplier 用 Element Plus，pda 用 Vant 4；不混用、不引入多余 UI 库。
- 请求统一走封装的 axios 实例 + `/api/{service}` 前缀（vite 代理 rewrite 去前缀直连微服务，不走网关）。
- token 存 `sessionStorage`（支持多标签页多账号）并在请求拦截器注入 `Authorization`；退出登录清理。
- 不写 TypeScript，统一 JavaScript；命名、目录结构遵循各自模块 AGENTS.md。

---

## 四、SQL 与迁移脚本规范

- 所有表结构变更走 `sql/` 下的增量迁移脚本，**不直接改 `schema.sql` 历史基线**（基线保持只增不删）。
- 迁移脚本用 `utf8mb4` 字符集执行，中文注释避免用 bash 重定向（历史乱码坑，用 heredoc）。
- 加列必须给默认值或可空，避免历史数据导入失败；涉及回填的组织/供应商关系脚本须幂等（`ON DUPLICATE KEY` / `INSERT IGNORE`）。
- 索引：外键关系字段、高频过滤字段（`org_id`、`supplier_id`、`order_no`）必须有索引。

---

## 五、评审红线（一票否决）

1. 破坏安全红线（见 `security-review.md`）：明文密码、裸 JWT payload、缺租户过滤。
2. 绕过状态机直接改单据状态。
3. 跨租户/跨供应商越权（IDOR 未校验归属）。
4. 编译不过、无迁移脚本支撑的字段变更。
