# AGENTS.md — web-supplier（供应商端）

> 面向 AI 代理的模块规约。

## 定位

供应商端（5174）：Element Plus，供应商查看/提交入库申请、对账、供货统计。

## 目录与职责

| 目录/文件 | 职责 |
| --- | --- |
| `utils/request.js` | axios 封装（baseURL `/api`，自动带 token） |
| `router/index.js` | 路由 |
| `layout/SimpleLayout.vue` | 简单布局 |
| `views/Login.vue` | 登录（含供应商注册入口） |
| `views/InboundApply.vue` | 入库申请 |
| `views/Statement.vue` | 对账单 |
| `views/SupplyStats.vue` | 供货统计 |

## 关键约定

1. **请求统一走 `utils/request.js`**，禁止裸 `import axios`。
2. **供应商身份隔离**：供应商端数据按当前登录供应商的 `supplierId` 过滤，后端从 token 取 supplierId（不信任前端传值）。
3. **供应商自助注册**：登录页带注册入口，接口 `POST /user/supplier/register`。
4. **登录返回字段**：token + `supplierId` + `userType=SUPPLIER`。

## 改动须知

- 供应商端只访问供应商相关接口（入库申请、对账、供货统计），不应越权访问老板侧的采购单审批等；
- 改请求路径注意 Vite 代理 rewrite 对齐。
