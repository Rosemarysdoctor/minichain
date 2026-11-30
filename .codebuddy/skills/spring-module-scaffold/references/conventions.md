# 项目约定参考（references/conventions.md）

本文件供 SKILL.md 引用，包含生成模块时的模板细节。

## 1. pom.xml 模板

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>com.minichain</groupId>
        <artifactId>minichain</artifactId>
        <version>1.0.0</version>
    </parent>
    <artifactId>minichain-<name></artifactId>
    <name>minichain-<name></name>

    <dependencies>
        <dependency>
            <groupId>com.minichain</groupId>
            <artifactId>minichain-common</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>
        <dependency>
            <groupId>com.baomidou</groupId>
            <artifactId>mybatis-plus-boot-starter</artifactId>
        </dependency>
        <dependency>
            <groupId>com.mysql</groupId>
            <artifactId>mysql-connector-j</artifactId>
            <scope>runtime</scope>
        </dependency>
        <dependency>
            <groupId>org.projectlombok</groupId>
            <artifactId>lombok</artifactId>
            <scope>provided</scope>
        </dependency>
    </dependencies>
</project>
```

## 2. application.yml 模板

```yaml
server:
  port: 810x   # 从 8106 起递增

spring:
  datasource:
    url: jdbc:mysql://localhost:3306/minichain?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai
    username: root
    password: root

mybatis-plus:
  configuration:
    map-underscore-to-camel-case: true
  global-config:
    db-config:
      id-type: assign_id

# TODO: 接入 Nacos 后替换为注册中心发现（spring.cloud.nacos.discovery）
```

## 3. 主类模板

```java
package com.minichain.<name>;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class <Name>Application {
    public static void main(String[] args) {
        SpringApplication.run(<Name>Application.class, args);
    }
}
```

## 4. Controller 模板

```java
package com.minichain.<name>.controller;

import com.minichain.common.Result;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/<name>")
public class <Name>Controller {

    @GetMapping("/ping")
    public Result<String> ping() {
        return Result.ok("<name>-service is running");
    }
}
```

## 5. 网关路由追加（minichain-gateway/application.yml）

```yaml
        - id: minichain-<name>
          uri: http://localhost:810x
          predicates:
            - Path=/api/<name>/**
          filters:
            - StripPrefix=2
```
