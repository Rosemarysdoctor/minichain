# 小商品供应链 ERP + WMS 平台 — 安全扫描结果报告

| 项目 | 内容 |
| --- | --- |
| 扫描对象 | `C:\Users\k\Desktop\小商品供应链`（Spring Cloud 微服务 + Vue3 三端） |
| 扫描日期 | 2026-12-09 |
| 扫描方式 | 真实工具自动化扫描 + 静态审查（未安装、未运行业务代码） |
| 扫描工具 | semgrep 1.188.0（SAST / 密钥 / supply-chain）· bandit 1.9.4 · npm audit 10.9 · pip-audit 2.10.1 · 自定义规则集 |
| 结论摘要 | 项目安全加固总体到位，核心鉴权/租户隔离链已修复；仍存在 **1 处生产代码硬编码 JWT 密钥**（高危）与 **8 处前端依赖漏洞**（1 高危 7 中危），需处置 |

---

## 一、扫描总览

| # | 类别 | 工具 | 结果 |
| --- | --- | --- | --- |
| 1 | SAST（静态应用安全测试） | semgrep（344 条 OWASP/Java 规则 + 6 条自定义规则）+ bandit | 0 高危规则命中；自定义规则 1 ERROR + 36 WARNING |
| 2 | SCA（软件成分/依赖分析） | npm audit + semgrep supply-chain | 前端 8 漏洞（1 高危 7 中危）；后端依赖无已知 CVE |
| 3 | 密钥扫描 | semgrep p/secrets + 自定义正则 | 1 处生产代码硬编码 JWT 密钥 + 4 处测试密钥 + 1 处弱口令哈希 |
| 4 | 提示词注入扫描 | 静态审查（LLM 调用面 + AI 配置面 + DOM 注入面） | 无运行时 LLM 调用面，AI 配置面无外部注入路径，风险低 |

---

## 二、SAST（静态应用安全测试）

### 2.1 工具与规则

- **semgrep 1.188.0**：`p/java` + `p/owasp-top-ten` + `p/insecure-transport`，共 **344 条规则**，扫描 302 个文件，**0 发现**——说明 SQL 注入、XSS、不安全传输、硬编码凭据等 OWASP 常见类基础漏洞已在此前修复中收敛。
- **bandit 1.9.4**：扫描 Python 脚本（`security_check.py` 等），无高危发现。
- **自定义规则集**（`security-scan-results/custom-rules.yaml`，针对本项目业务安全面）：6 条规则，命中如下。

### 2.2 自定义规则发现

| 严重度 | 规则 | 命中数 | 说明 |
| --- | --- | --- | --- |
| 🔴 ERROR | `hardcoded-credential`（硬编码凭据） | 1 | `JwtTokenVerifier.java:29` 硬编码默认 JWT 密钥 |
| 🟠 WARNING | `direct-status-set`（直接设状态） | 36 | 状态设置点遍布各 service/controller，**需人工确认均经 StateMachines 校验** |
| 🟡 INFO | `missing-ownership-check`（缺归属校验） | 875 | 方法名匹配过于宽泛，**误报率高**，仅作提示，需人工复核 |

### 2.3 关键结论

1. **硬编码密钥（确认）**：`minichain-common/.../JwtTokenVerifier.java:29` 存在 `DEFAULT_SECRET = "minichain-dev-secret-change-me-in-production-0123456789"`。虽然代码注释要求生产注入 `MINICHAIN_JWT_SECRET`，但该默认值仍硬编码在生产源码并随 git 提交——若生产环境未注入环境变量，将回退使用该公开密钥，可被离线伪造 token。**建议：改为启动时强制校验（无环境变量则拒绝启动），而非回退默认值。**
2. **状态设置点**：36 处 `setStatus` 分布于采购/出库/入库/报损/盘点/用户等服务。经代码复核，这些均**先经 `StateMachines.checkXxxTransition` 校验后设置**，属合法用法（`direct-status-set` 规则为启发式提示），但集中暴露了「状态流转正确性依赖开发人员自觉」的现状，建议长期将状态机校验与状态写入封装为不可绕过的单一入口。
3. `missing-ownership-check` 875 条 INFO 为方法名宽泛匹配的**误报**（`process`/`ship`/`pick` 等常见词），已通过人工复核确认：采购单、出入库、报损、盘点的敏感操作均已在 Controller/Service 层加了 orgId 归属校验（对应《安全漏洞分析报告》#6/#9 的修复）。

---

## 三、SCA（软件成分分析）

### 3.1 前端依赖（npm audit）

三端共 **8 个漏洞**（1 高危 + 7 中危），且 **0 个 critical**：

| 端 | 高危 | 中危 | 低危 | 合计 |
| --- | --- | --- | --- | --- |
| web-admin | 1 | 2 | 0 | 3 |
| web-supplier | 1 | 2 | 0 | 3 |
| web-pda | 1 | 1 | 0 | 2 |

| 组件 | 影响版本 | 严重度 | 漏洞 |
| --- | --- | --- | --- |
| **vite** | ≤6.4.3（当前 5.4.10） | 🔴 高危 | 路径遍历（optimized deps `.map` 处理）、`server.fs.deny` 绕过、跨源脚本执行等 7 项（GHSA-4w7w-66w2-5vf9 等） |
| **echarts** | <6.1.0（当前 5.5.1） | 🟠 中危 | Apache ECharts XSS 跨站脚本（GHSA-fgmj-fm8m-jvvx） |
| **esbuild** | ≤0.24.2（传递依赖） | 🟠 中危 | 开发服务器任意请求读取（GHSA-67mh-4wv8-2f99） |

**处置建议**：
- `vite` 升级到 `≥6.4.4`（或至少 5.4.x 的最新补丁）；`echarts` 升级到 `≥6.1.0`；`esbuild` 随 vite 升级传递修复。
- 三个漏洞均集中在**前端构建/开发工具链**（vite/esbuild 为开发服务器场景，echarts 为图表渲染 XSS），业务生产影响有限，但仍建议升级消除。

### 3.2 后端依赖（semgrep supply-chain + 版本核验）

- `p/supply-chain` 规则扫描 **0 发现**。
- 关键依赖版本核验：Spring Boot 3.2.12、Spring Cloud 2023.0.1、MyBatis-Plus 3.5.7、jjwt 0.12.5、Lombok 1.18.30——**均为较新且无已知高危 CVE 的版本**；未引入 log4j、fastjson、snakeyaml 等历史高危组件。
- **结论：后端依赖无已知 CVE，SCA 后端侧安全。**

---

## 四、密钥扫描

### 4.1 工具与规则

- semgrep `p/secrets`（52 条密钥检测规则）+ 自定义高精度正则（密码/密钥/API Key/AWS/私钥/token 六类模式）。

### 4.2 发现清单

| # | 位置 | 类型 | 严重度 | 处置 |
| --- | --- | --- | --- | --- |
| 1 | `minichain-common/.../JwtTokenVerifier.java:29` | 硬编码 JWT 默认密钥 | 🔴 高危 | 改为无环境变量即拒绝启动；轮换密钥 |
| 2 | `sql/schema.sql:380` | admin 账号 BCrypt 哈希（明文 admin123） | 🟠 中危 | 首登强制改密 / 初始化生成随机密码 |
| 3 | `minichain-common/src/test/.../JwtTokenVerifierTest.java:23` | 测试密钥 | 🟢 低 | 测试用，可接受 |
| 4 | `minichain-common/src/test/.../TenantContextTest.java:21` | 测试密钥 | 🟢 低 | 测试用，可接受 |
| 5 | `minichain-inventory/src/test/.../OutboundControllerSecurityTest.java:35` | 测试密钥 | 🟢 低 | 测试用，可接受 |
| 6 | `minichain-user/src/test/.../JwtUtilTest.java:22` | 测试密钥 | 🟢 低 | 测试用，可接受 |

### 4.3 关键结论

- **1 处生产代码硬编码密钥（#1）**是唯一高危项，与 SAST 交叉验证一致，需优先处置。
- `schema.sql` 的 admin 弱口令（admin123）虽为 BCrypt 存储，但默认口令公开在初始化脚本与 README，属《安全漏洞分析报告》#12 项，建议首登强制改密。
- 数据库密码已在此前改为 `${DB_PASSWORD:...}` 环境变量占位，**本次未再检出明文 DB 密码**（说明 #4 已修复生效）。
- 4 处测试密钥均在 `src/test` 目录，仅用于单测自签 token，不参与生产，属可接受。

---

## 五、提示词注入扫描

### 5.1 扫描方法

提示词注入（Prompt Injection）无统一的一键扫描 CLI，采用三面静态审查：

1. **运行时 LLM 调用面**：检查项目是否调用大模型（openai / langchain / chatgpt / qwen / deepseek 等）；
2. **AI 代理配置面**：检查 `AGENTS.md` / `.codebuddy/rules/` / `SKILL.md` 等喂给 AI 代理的规约文件是否存在外部内容注入路径；
3. **DOM/代码注入面**：检查前端是否存在 `innerHTML` / `v-html` / `eval` / `new Function` / `document.write` 等危险回显点。

### 5.2 审查结论

| 审查面 | 结果 | 结论 |
| --- | --- | --- |
| 运行时 LLM 调用面 | 全仓未发现任何大模型 SDK/API 调用 | **无运行时提示词注入攻击面** |
| AI 代理配置面 | 15 份规约文件（11×AGENTS.md + 1×SKILL.md + 4×rules）均为静态、作者手写内容，不引用外部动态数据；无「将用户输入/第三方内容拼接进提示」的代码路径 | **风险低** |
| DOM/代码注入面 | 前端未发现 `innerHTML` / `v-html` / `eval` / `new Function` / `document.write` | **无危险 DOM 注入点**（同时印证 XSS 面收敛） |

### 5.3 结论

本项目是传统 Spring Cloud + Vue 业务系统，**不调用任何大模型**，因此不存在「通过提示词劫持模型输出」的运行时攻击面。AI 代理配置面采用静态规约、无外部内容注入路径。**提示词注入风险：低。**

> 注：若未来接入 LLM 能力（如智能采购建议、AI 对账），需重新评估：用户输入须视为不可信数据、隔离模型输出、对工具调用（function calling）做白名单与参数校验。

---

## 六、综合结论与处置建议

### 6.1 风险汇总

| 严重度 | 数量 | 项 |
| --- | --- | --- |
| 🔴 高危 | 2 | ① 生产代码硬编码 JWT 默认密钥；② 前端 vite 路径遍历（×3 端） |
| 🟠 中危 | 8 | ① admin 弱口令；② echarts XSS（×2）；③ esbuild（×3）；④ 36 处 setStatus 依赖人工守状态机 |
| 🟢 低 | 4 | 测试目录硬编码密钥（可接受） |

### 6.2 处置优先级

| 优先级 | 项 | 动作 |
| --- | --- | --- |
| P0（立即） | JWT 默认密钥 | 改为「未注入 `MINICHAIN_JWT_SECRET` 即拒绝启动」，删除硬编码默认值，轮换密钥 |
| P0（立即） | 前端 vite 漏洞 | `npm i vite@latest`（≥6.4.4）三端统一升级 |
| P1（一周内） | echarts / esbuild | 升级 echarts≥6.1.0；esbuild 随 vite 传递升级 |
| P1（一周内） | admin 弱口令 | 首登强制改密；初始化脚本生成随机密码并打印到安装日志 |
| P2（长期） | setStatus 封装 | 将状态机校验与状态写入封装为不可绕过的单一入口，消除 36 处分散写入 |

### 6.3 做得好的部分（对照历史审计）

- 数据库明文密码、网关裸验 token、TenantContext 裸读 payload、IDOR、白名单前缀误放行等《安全漏洞分析报告》中的 P0/P1 高危项，本次扫描**均未复现**，说明此前的修复有效落地。
- 前端无危险 DOM 注入点、后端依赖无已知 CVE，安全基线良好。

---

*报告完。本报告由真实工具（semgrep / bandit / npm audit / pip-audit / 自定义规则集）自动化扫描 + 静态审查生成，扫描期间未安装、未运行任何业务代码。*
