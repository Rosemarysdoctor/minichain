---
name: spring-module-scaffold
description: 为「小商品供应链 ERP + WMS 管理平台（MiniChain）」生成符合项目规范的 Spring Cloud 微服务模块脚手架。当用户要求新增一个微服务模块、加一个服务、创建 xxx-service、生成模块骨架时触发。产出：pom.xml、主类、application.yml、统一 Controller 返回结构，严格遵守项目约定。
---

# Spring Cloud 微服务模块脚手架生成

## 目标

为 MiniChain 项目一键生成一个新的微服务模块，保证与既有 7 个模块（minichain-common/gateway/user/product/purchase/inventory/report）结构、风格完全一致。

## 必须遵守的项目约定

1. 端口分配：网关 8080，用户 8101，商品 8102，采购 8103，库存 8104，报表 8105，**新模块从 8106 起递增**（先读取各模块 application.yml 确认已占用端口）。
2. 包名：`com.minichain.<服务名>`，主类 `<Xxx>Application`。
3. 父 POM 已存在，不要改动 `<modules>` 之外的依赖管理；新模块 artifactId 为 `minichain-<服务名>`，版本继承父 POM。
4. 必须引入 `minichain-common`、`spring-boot-starter-web`、`mybatis-plus-boot-starter`、`mysql-connector-j`、`lombok`。
5. Controller 一律返回 `com.minichain.common.Result<T>`，分页返回 `PageResult<T>`；业务异常抛 `BizException`。
6. 实体统一：`@TableName` + `@TableId(type = IdType.ASSIGN_ID)`，含 `createTime/updateTime`（`@TableField(fill = ...)`）。
7. application.yml 必须包含：server.port、spring.datasource（minichain 库）、mybatis-plus 配置，以及 nacos 预留注释。
8. 生成后：把新模块追加进根 pom.xml 的 `<modules>`，在 minichain-gateway 的 application.yml 静态路由中追加 `/api/<服务名>/**` 路由，并在 README.md 的工程结构表中补一行。
9. 骨架处用 `TODO` 注释标注扩展点，不写假实现。

## 生成清单

```
minichain-<name>/
├── pom.xml
└── src/main/
    ├── java/com/minichain/<name>/
    │   ├── <Name>Application.java
    │   ├── controller/<Name>Controller.java   # 一个示例接口，返回 Result.ok()
    │   ├── service/<Name>Service.java
    │   ├── mapper/                            # MyBatis-Plus BaseMapper
    │   └── entity/                            # 按需求给实体
    └── resources/application.yml
```

详细模板见 references/conventions.md。

## 执行步骤

1. 询问用户：模块名、端口（默认自动分配下一个）、核心实体/接口需求；
2. 按上述约定生成全部文件；
3. 更新根 pom.xml、网关路由、README；
4. 输出生成文件清单与启动命令（`mvn spring-boot:run -pl minichain-<name>`）。
