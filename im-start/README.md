# im-start

启动模块，唯一知道所有实现模块的"编排层"。

## 内容

| 文件 | 说明 |
|---|---|
| `MiniImApplication.java` | Spring Boot 启动类，`scanBasePackages = "com.miniim"` |
| `application.yml` | 主配置（MySQL、Redis、IM 参数） |
| `application-dev.yml` | 开发环境 Profile（JSON + WebSocket + Direct） |
| `application-prod.yml` | 生产环境 Profile（Protobuf + Netty + RocketMQ） |
| `schema.sql` | 数据库初始化 DDL |

## 依赖

`im-start` 的 `pom.xml` 引入了**所有实现模块**：

```
im-gateway
im-protocol-json, im-protocol-protobuf
im-transport-websocket, im-transport-netty
im-codec-default
im-router-direct
im-registry-redis
```

上层代码（Gateway、Message、User）只依赖接口 jar。实际运行时，`im-start` 通过 Maven 把具体实现打入 classpath，Spring 的 `@ConditionalOnProperty` 决定装配哪个 Bean。

## 启动方式

```bash
# 开发环境
mvn spring-boot:run

# 指定 Profile
mvn spring-boot:run -Dspring-boot.run.profiles=prod

# 打包运行
mvn clean package -DskipTests
java -jar im-start/target/im-start-1.0.0-SNAPSHOT.jar --spring.profiles.active=prod
```

## Profile 对比

| 配置项 | dev | prod |
|---|---|---|
| protocol | json | protobuf |
| transport | websocket | netty |
| router | direct | rocketmq |
| registry | redis | nacos |
| SQL 日志 | 开启 | 关闭 |
