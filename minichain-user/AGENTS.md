# AGENTS.md — minichain-user（用户服务）

> 面向 AI 代理的模块规约。

## 定位

用户服务（8101）：JWT 登录、RBAC 权限、老板/供应商自助注册、组织/仓库/供应商主数据。

## 目录与职责

| 目录/类 | 职责 |
| --- | --- |
| `controller/AuthController.java` | 登录 `/login`、老板注册 `/register`、供应商注册 `/supplier/register`、当前用户 `/me` |
| `controller/RoleController.java` | 角色管理 |
| `controller/UserController.java` | 用户管理 |
| `util/JwtUtil.java` | JWT 生成（签发），密钥读 `JwtConfig` |
| `util/PasswordUtil.java` | BCrypt 加密/比对 |
| `config/JwtConfig.java` | JWT 配置（`minichain.jwt`，密钥 `MINICHAIN_JWT_SECRET`） |
| `aspect/PermissionAspect.java` | `@RequiresPermission` 权限切面 |
| `annotation/RequiresPermission.java` | 权限注解 |
| entity/mapper | 组织、仓库、供应商、用户、角色、权限（5 张 RBAC 表） |

## 关键约定

1. **密码只走 `PasswordUtil`**（BCrypt），禁止明文比对或落库。
2. **JWT 签发用 `JwtUtil`**，携带 `userId`/`orgId`/`supplierId`/`userType`；密钥读环境变量，禁止硬编码。
3. **角色类型**（`sys_user.user_type`）：`ADMIN`(超管)/`OWNER`(老板)/`STAFF`(员工)/`SUPPLIER`(供应商)。
4. **注册接口要事务**（`@Transactional`）：老板注册 = 建组织 + 建仓库 + 建账号，任一步失败要回滚。
5. **账号唯一性**：注册前查 `sys_user` 用户名是否已占用。
6. **权限注解**：`@RequiresPermission("xxx:yyy")`，`PermissionAspect` 支持 `*` 通配与 `xxx:*` 前缀匹配。

## 改动须知

- 改登录/注册逻辑涉及网关白名单（gateway 的 `WHITELIST`）需同步；
- 新增接口若需鉴权，评估是否补 `@RequiresPermission`；
- 登录接口暂未接验证码/限流（TODO），属生产前待补项。
