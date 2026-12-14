# AGENTS.md — minichain-report（报表服务）

> 面向 AI 代理的模块规约。

## 定位

报表服务（8105）：周转率、出入库趋势、大屏汇总、供货统计。

## 目录与职责

| 目录/类 | 职责 |
| --- | --- |
| `controller/ReportController.java` | 报表接口（周转率、趋势、大屏、供货统计） |
| `mapper/ReportMapper.java` | 报表查询 SQL |

## 关键约定

1. **供货统计按 supplierId 隔离**：从 token 取 `supplierId`，只统计当前供应商的供货数据。
2. **报表查询走 Mapper**：复杂统计用自定义 SQL（`@Select` / XML），避免在 Controller 里拼大段逻辑。
3. **统一返回**：`Result<T>` / `PageResult<T>`。

## 改动须知

- 当前 report 直查业务库（骨架简化），生产应改为走数据聚合服务或各服务 API（见 README「预留扩展点」）；
- 新增报表接口注意大屏汇总的性能（避免全表扫描）。
