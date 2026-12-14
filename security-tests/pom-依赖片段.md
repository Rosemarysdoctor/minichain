# pom.xml 测试依赖补充片段

版本由父工程 spring-boot-starter-parent（3.2.12）统一管理，无需指定版本号。

## minichain-common/pom.xml

```xml
<!-- 测试 -->
<dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <scope>test</scope>
</dependency>
```

## minichain-user/pom.xml

```xml
<!-- 测试 -->
<dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.mockito</groupId>
    <artifactId>mockito-core</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.springframework</groupId>
    <artifactId>spring-test</artifactId>
    <scope>test</scope>
</dependency>
```

## minichain-purchase/pom.xml

```xml
<!-- 测试 -->
<dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.mockito</groupId>
    <artifactId>mockito-core</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.springframework</groupId>
    <artifactId>spring-test</artifactId>
    <scope>test</scope>
</dependency>
```

## minichain-inventory/pom.xml

无需补充——已自带 `spring-boot-starter-test`（包含 JUnit 5 + Mockito + spring-test）。

## 覆盖率统计（父 pom.xml）

父工程已接入 JaCoCo 0.8.12，`mvn test` 后各模块生成 `target/site/jacoco/index.html`；`mvn verify` 会执行覆盖率门禁，要求每个模块行覆盖率 ≥ 60%，不达标则构建失败。

```xml
<properties>
    <!-- exec 数据写到系统临时目录，规避中文路径下 agent 写文件失败 -->
    <jacoco.destFile>${java.io.tmpdir}/jacoco-${project.artifactId}.exec</jacoco.destFile>
    <jacoco.dataFile>${java.io.tmpdir}/jacoco-${project.artifactId}.exec</jacoco.dataFile>
</properties>
```

统计口径排除 `entity / dto / config / mapper / *Application`（纯数据类与框架配置），并配合根目录 `lombok.config` 的 `lombok.addLombokGeneratedAnnotation = true` 剔除 Lombok 生成方法，聚焦业务代码。
