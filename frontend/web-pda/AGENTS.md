# AGENTS.md — web-pda（仓库 PDA 端）

> 面向 AI 代理的模块规约。

## 定位

仓库 PDA 端（5175）：Vant 4 移动端，扫码入库/出库、报损、盘点。

## 目录与职责

| 目录/文件 | 职责 |
| --- | --- |
| `utils/request.js` | axios 封装（baseURL `/api`，自动带 token） |
| `router/index.js` | 路由 |
| `views/Login.vue` | 登录 |
| `views/Home.vue` | 首页 |
| `views/ScanInbound.vue` | 扫码入库 |
| `views/ScanOutbound.vue` | 扫码出库（拣货） |
| `views/LossReport.vue` | 报损 |
| `views/Stocktake.vue` | 盘点 |

## 关键约定

1. **请求统一走 `utils/request.js`**，禁止裸 `import axios`。
2. **移动端 UI 用 Vant 4**（区别于 admin/supplier 的 Element Plus）。
3. **扫码场景**：出库按单号加载拣货明细、扫码拣货（FEFO）；入库扫码上架；报损/盘点提交。
4. **归属校验**：出库单按 `outboundNo` 查询已按 orgId 隔离，后端会校验归属。

## 改动须知

- PDA 端接口多为 POST 操作（pick/ship/scan/submit/review），注意与后端 Controller 路径对齐；
- 改扫码交互注意移动端手势与输入框聚焦（扫码枪回车提交）。
