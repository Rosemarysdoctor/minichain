---
description: 前端 Vue3 / Vite 开发规约。修改前端代码时按需加载。
globs: "frontend/**/*.js,frontend/**/*.vue"
---

# 前端开发规约

## 三端与技术
| 端 | 端口 | UI 库 | 定位 |
| --- | --- | --- | --- |
| web-admin | 5173 | Element Plus + ECharts | 商户管理后台 |
| web-supplier | 5174 | Element Plus | 供应商端 |
| web-pda | 5175 | Vant 4 | 仓库 PDA 端（移动端） |

## 关键约束
1. 请求统一走各端 `src/utils/request.js`（baseURL `/api`，自动带 token），禁止裸 `import axios`。
2. token 存 sessionStorage（支持多标签页多账号），拦截器自动加 `Authorization: Bearer`，401 跳登录。
3. 开发环境 Vite 代理直连微服务（不走 8080 网关），rewrite 去掉 `/api/{service}` 前缀——改请求路径务必与后端 `@RequestMapping` 对齐。
4. 新增页面需在 `router/index.js` 注册路由。
5. 供应商端数据按 `supplierId` 隔离（后端从 token 取），前端不越权访问老板侧接口。

## 安全
- 注意 XSS：用户输入回显时做转义，避免 token 被窃取。
- 登录/注册入口：admin 带老板注册，supplier 带供应商注册。
