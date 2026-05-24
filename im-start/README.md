# im-start

启动模块，唯一知道所有实现模块的"编排层"。

## 内容

| 文件 / 类 | 说明 |
|---|---|
| `MiniImApplication.java` | Spring Boot 启动类，`scanBasePackages = "com.miniim"`，通过 `@Import` 加载各模块自动配置 |
| `application.yml` | 主配置（MySQL、Redis、IM 参数） |
| `application-dev.yml` | 开发环境 Profile（JSON + WebSocket + Direct） |
| `application-prod.yml` | 生产环境 Profile（Protobuf + Netty + RocketMQ） |
| `schema.sql` | 数据库初始化 DDL |
| `logback-spring.xml` | Logback 配置：异步按天滚动，每模块独立日志文件 |

### 配置类

| 类 | 说明 |
|---|---|
| `WebSocketConfig` | 注册 Spring WebSocket `/ws` 端点，桥接到 `TransportServer`（`im.transport.type=websocket` 时生效） |
| `SecurityConfig` | Spring Security 配置：CORS、无状态 Session、放行所有请求（JWT 鉴权交由 `JwtInterceptor`） |
| `JwtInterceptor` | HTTP `HandlerInterceptor`：拦截 `/api/**`，提取 Bearer Token 校验 JWT，放行登录/注册 |
| `WebMvcConfig` | 注册 `JwtInterceptor`，配拦截路径与排除路径 |
| `RedisConfig` | 自定义 `RedisTemplate<String, Object>`，Key 用 `StringRedisSerializer`，Value 用 `GenericJackson2JsonRedisSerializer` |
| `GlobalExceptionHandler` | `@RestControllerAdvice` 全局异常处理：`BizException` → 业务错误码，参数异常 → 1001，未知异常 → 1000 |
| `LogCleanupTask` | 启动时清理 7 天前的 `.log` 文件 |

## 依赖

`im-start` 的 `pom.xml` 引入了**所有实现模块**：

```
im-gateway
im-protocol-json, im-protocol-protobuf
im-transport-websocket, im-transport-netty
im-codec-default
im-router-direct
im-registry-redis
spring-boot-starter-security
spring-boot-starter-actuator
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

## 日志体系

`logback-spring.xml` 配置了异步按天滚动的日志系统：

- **控制台** — 彩色格式，GBK 编码
- **总日志** — `logs/mini-im.log`，按天滚动保留 7 天
- **错误日志** — `logs/mini-im-error.log`，仅 ERROR 级别，保留 30 天
- **模块日志** — 每模块独立目录和文件，异步写入（`AsyncAppender`，queueSize=256，neverBlock=true）：
  - `im-gateway` / `im-message` / `im-user` / `im-transport`
  - `im-protocol` / `im-codec` / `im-router` / `im-registry` / `im-common`
