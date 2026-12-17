# AGENTS.md — web-admin（商户管理后台）

> 面向 AI 代理的模块规约。

## 定位

商户管理后台（5173）：Element Plus + ECharts，老板/员工管理商品、库存、采购、仓库、供应商、大屏。

## 目录与职责

| 目录/文件 | 职责 |
| --- | --- |
| `utils/request.js` | axios 封装（baseURL `/api`，自动带 token） |
| `router/index.js` | 路由（登录守卫） |
| `layout/AdminLayout.vue` | 后台布局 |
| `views/Dashboard.vue` | 数据大屏 |
| `views/SkuList.vue` / `Inventory.vue` / `InventoryLog.vue` | 商品/库存/流水 |
| `views/PurchaseOrder.vue` | 采购单 |
| `views/InboundReceipt.vue` | 待收货（商户确认收货） |
| `views/Outbound.vue` | 出库单管理（列表/创建/完成出库） |
| `views/Supplier.vue` / `Warehouse.vue` / `StockAlert.vue` | 供应商/仓库/预警 |
| `views/Login.vue` | 登录（含老板注册入口） |

## 关键约定

1. **请求统一走 `utils/request.js`**，禁止裸 `import axios`。
2. **token 存 sessionStorage**（支持多标签页多账号），请求拦截器自动加 `Authorization: Bearer`；401 跳登录。
3. **UI 用 Element Plus**，图表用 ECharts。
4. **路由前缀对齐**：前端请求 `/api/{service}/xxx`，Vite 代理直连微服务并去掉前缀（不走 8080 网关）。
5. **登录/注册**：登录页带「老板注册」入口，注册接口 `POST /user/register`。

## 改动须知

- 改请求路径注意 Vite 代理 rewrite 与后端 `@RequestMapping` 对齐；
- 新增页面需在 `router/index.js` 注册路由。
