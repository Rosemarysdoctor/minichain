# MiniChain 测试代码包（security-tests）

打包日期：2026-12-14 · 状态：**178 条测试全部通过**，**整体行覆盖率 80.7%**（`mvn verify` 验证，含 60% 覆盖率门禁，BUILD SUCCESS）

本包包含为《小商品供应链 ERP + WMS 平台》编写的**业务逻辑测试 + 安全回归测试**、一个对运行中网关做渗透式验证的在线脚本，以及 JaCoCo 覆盖率门禁配置说明。安全回归用例对应《安全漏洞分析报告》中的修复项，用于防止漏洞再次引入。

## 一、覆盖率达标情况

JaCoCo 0.8.12 行覆盖率（统计口径排除 `entity / dto / config / mapper / *Application`，并用 `lombok.config` 剔除 Lombok 生成方法，聚焦业务代码）：

| 模块 | 行覆盖率 | 覆盖/总行 | 分支覆盖率 |
| --- | --- | --- | --- |
| minichain-common | 95.5% | 106/111 | 82.8% |
| minichain-user | 97.6% | 207/212 | 75.4% |
| minichain-purchase | 84.7% | 272/321 | 73.5% |
| minichain-inventory | 70.9% | 471/664 | 60.0% |
| **整体** | **80.7%** | **1056/1308** | — |

四个模块均 ≥ 60%（最低 minichain-inventory 70.9%）。父 pom 已配置 `jacoco:check`（绑定 `verify` 阶段，BUNDLE 级 LINE COVEREDRATIO ≥ 0.60），覆盖率回落会导致构建失败；`mvn test` 后各模块生成 `target/site/jacoco/index.html` 可查看明细。

## 二、目录结构（28 个测试类，与各模块 src/test 一一对应）

```
security-tests/
├── minichain-common/src/test/java/com/minichain/common/          (27 条)
│   ├── StateMachinesTest.java            # 采购单状态机：合法/非法流转（9）
│   ├── JwtTokenVerifierTest.java         # JWT 验签：伪造/篡改/过期全拒绝（7，审计 #1/#2/#3 回归）
│   ├── TenantContextTest.java            # 租户上下文：伪造租户身份不采信（6，审计 #2 回归）
│   └── CommonUtilsTest.java              # Result/PageResult/异常与工具方法（5）
├── minichain-user/src/test/java/com/minichain/user/              (37 条)
│   ├── util/JwtUtilTest.java             # 签发-解析闭环、过期/异密钥拒绝（6）
│   ├── util/PasswordUtilTest.java        # BCrypt 加盐、错误密码拒绝（5）
│   ├── aspect/PermissionAspectTest.java  # 401/403、* 通配、前缀匹配（8）
│   ├── controller/AuthControllerTest.java      # 登录/注册/me 接口（9）
│   ├── controller/UserControllerTest.java      # 用户管理接口（6）
│   └── controller/RoleControllerTest.java      # 角色接口（3）
├── minichain-purchase/src/test/java/com/minichain/purchase/      (54 条)
│   ├── service/PurchaseOrderServiceSecurityTest.java  # IDOR 归属校验、职责分离、防丢单（10，审计 #6/#7 回归）
│   ├── service/LocalMessageServiceTest.java    # 本地消息表保存/发送（8）
│   ├── service/ConsumeRecordServiceTest.java  # 消费幂等表（3）
│   ├── service/FlowableApprovalServiceTest.java # 审批骨架（1）
│   ├── controller/PurchaseOrderControllerTest.java       # 采购单接口（9）
│   ├── controller/SupplierControllerTest.java           # 供应商接口（5）
│   ├── controller/SupplierRelationControllerTest.java   # 供应关系接口（9）
│   ├── consumer/InventoryMessageConsumerTest.java      # 消息消费幂等（6）
│   └── task/LocalMessageCompensationTest.java          # 补偿任务防丢单（3）
├── minichain-inventory/src/test/java/com/minichain/inventory/    (60 条)
│   ├── controller/OutboundControllerSecurityTest.java  # 跨组织拣货/发货 403、字段注入防护（8，审计 #9/#14 回归）
│   ├── service/OutboundServiceTest.java       # 出库状态流转（7）
│   ├── service/InboundServiceTest.java        # 入库流程（6）
│   ├── service/LossReportServiceTest.java     # 报损流程（5）
│   ├── service/StocktakeServiceTest.java      # 盘点流程（7）
│   ├── service/StockAlertServiceTest.java     # 库存预警（6）
│   ├── service/RuleBasedLocationAllocatorTest.java # 库位分配规则（5）
│   ├── service/FefoPlannerTest.java          # FEFO 批次分配（8，项目原有测试）
│   └── util/DistributedLockUtilTest.java     # 分布式锁 SETNX/Lua 语义（8）
├── scripts/
│   └── security_check.py                 # 在线安全验证脚本（7 项渗透式检查）
├── pom-依赖片段.md                        # 各模块 pom 测试依赖 + JaCoCo 门禁配置说明
└── README.md
```

## 三、如何引入项目

1. 把每个 `security-tests/<模块>/src/test` 目录下的内容**合并**到对应模块的 `src/test` 目录（`FefoPlannerTest` 已存在则跳过）；
2. 按 `pom-依赖片段.md` 给 common / user / purchase 三个模块的 pom.xml 补充测试依赖（inventory 已自带 `spring-boot-starter-test`），并在父 pom 接入 JaCoCo 插件与 `check` 门禁；
3. 运行：

```bash
# 四个模块全部测试
mvn test -pl minichain-common,minichain-user,minichain-purchase,minichain-inventory

# 整仓（含覆盖率门禁）
mvn verify
```

预期结果：**Tests run: 178, Failures: 0, Errors: 0**，覆盖率门禁通过（BUILD SUCCESS）。

## 四、在线安全验证脚本

服务启动后（start.bat 或 scripts/start-backend.sh），执行：

```bash
python scripts/security_check.py            # 默认网关 http://localhost:8080
python scripts/security_check.py http://localhost:8080
```

检查项：

| # | 检查 | 期望结果 |
| --- | --- | --- |
| 1 | 无 token 访问受保护接口 | 401 |
| 2 | 垃圾 token（非 JWT） | 401 |
| 3 | 伪造 unsigned JWT（payload 声称租户身份） | 401（审计 #2 回归） |
| 4 | 白名单前缀绕过 `/api/user/login-bypass` | 401（审计 #13 回归） |
| 5 | admin/admin123 登录 | 200 + token |
| 6 | 合法 token 访问受保护接口 | 200 |
| 7 | 下游 8101–8105 直连暴露检查 | 全部不可直连（审计 #5） |

退出码：全部通过为 0，可用于 CI 流水线。

## 五、安全测试与审计报告的对应关系

| 审计漏洞 | 回归测试 |
| --- | --- |
| #1 网关只验 token 非空 | `JwtTokenVerifierTest`（异密钥/过期拒绝）+ security_check.py #1–2 |
| #2 TenantContext 裸读 payload | `TenantContextTest.forgedPayloadNotTrusted` + security_check.py #3 |
| #3 JWT 默认密钥泄露 | `JwtTokenVerifierTest.wrongSecretRejected`、`JwtUtilTest.foreignSecretRejected` |
| #5 下游端口直连 | security_check.py #7 |
| #6 采购单 IDOR | `PurchaseOrderServiceSecurityTest`（approve/submit/placeOrder/cancel 跨组织拒绝） |
| #7 审批失控 | `PurchaseOrderServiceSecurityTest.selfApprovalRejected`（职责分离） |
| #8 RBAC 覆盖不全 | `PermissionAspectTest`（切面行为基线） |
| #9 库存接口无租户过滤 | `OutboundControllerSecurityTest`（pick/ship 跨组织 403） |
| #13 白名单前缀误放行 | security_check.py #4 |
| #14 convertValue 字段注入 | `PurchaseOrderServiceSecurityTest.createForcesOrgId`、`OutboundControllerSecurityTest.createForcesOrgIdFromToken` |

## 六、已知架构注意事项

- 业务层将"token 解析不出 orgId"视为**平台超管**放行（`forgedTokenRejectedAtParse` 用例有说明），因此网关验签是唯一防线，务必确保下游服务对外不可直连。建议后续给超管身份增加显式 claim（如 `userType=ADMIN`）做双重判断。
- 测试全部使用 Mockito 全 Mock + jjwt 自签 token，不依赖 MySQL/Redis/RabbitMQ，可在任何环境直接运行。
- JaCoCo 的 exec 数据文件写到系统临时目录（`${java.io.tmpdir}/jacoco-${project.artifactId}.exec`），用于规避中文路径下 agent 写文件失败的问题。
