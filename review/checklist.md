# 提交流程与评审检查清单

> 提交/合入前逐项打勾。任一红线项未过 = 不得提交。

## 提交流程

1. 本地编译：`mvn clean install -DskipTests` 退出码 0；
2. 停掉占用 jar 的 java 进程后再打包（历史坑：文件被锁）；
3. 运行增量迁移脚本（如有字段变更）；
4. `git commit`（默认只本地提交，**不擅自 push**，除非用户明确要求）；
5. 提交信息用 `feat/fix/docs/refactor/security` 前缀 + 一句话说明。

## 代码检查清单

- [ ] Controller 返回 `Result`，业务失败抛 `BizException`。
- [ ] 数据访问仅 MyBatis-Plus，动态 SQL 用 `<if>`。
- [ ] 状态流转走 `StateMachines`。
- [ ] 写操作带 `@Transactional`，库存变更带分布式锁。
- [ ] 实体字段与数据库列双对齐，有迁移脚本。

## 安全检查清单（红线）

- [ ] 无明文密码/密钥，走环境变量占位。
- [ ] JWT 验签走 `JwtTokenVerifier`，无裸 payload。
- [ ] 所有查询按 orgId/supplierId 过滤，单据操作有归属校验。
- [ ] 创建接口 DTO 白名单，无 `convertValue` 直转实体。
- [ ] 审批/复核人从 token 取，有职责分离。

## 测试与文档清单

- [ ] 新增/改动逻辑有对应测试或手工验证记录。
- [ ] 更新对应模块 AGENTS.md、根 README（如影响启动/配置）。
- [ ] 新增迁移脚本登记到 `sql/` 并在此处备注。

## 状态机登记表（新增流转在此登记）

| 单据 | 状态集 | 最近变更 |
| --- | --- | --- |
| 采购单 | DRAFT / PENDING_APPROVAL / APPROVED / ORDERED / PARTIAL_ARRIVED / COMPLETED / CANCELLED | 加 creator_id/approver_id 职责分离 |
| 出库单 | WAIT_PICK / PICKING / WAIT_REVIEW / SHIPPED | 加 org_id 隔离 |
| 收货单 | WAIT_RECEIVE / RECEIVING / FINISHED | 加 org_id 隔离 |
| 报损单 | WAIT_APPROVE / APPROVED / PROCESSED / REJECTED | 审批人改从 token 取 |
| 盘点单 | WAIT_COUNT / COUNTING / WAIT_REVIEW / FINISHED | 加 org_id 隔离 |
