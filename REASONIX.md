# Mini-IM — REASONIX.md

> 分布式即时通讯后端框架，七层协议栈，支持多协议/多传输层可切换。

## Stack

- **Java 17** + Spring Boot 3.2.5 + Maven (w/ `mvnw` wrapper)
- **Netty 4.1.112** — TCP 传输层实现
- **Protobuf 3.25.3** — 生产环境序列化
- **MyBatis-Plus 3.5.7** — ORM
- **RocketMQ 5.2.0** — 分布式消息路由
- **Vue 3 + Vite + Pinia + Element Plus** — `im-client-web/` 前端

## Layout

| 路径 | 内容 |
|------|------|
| `im-start/` | 启动模块 — `MiniImApplication`，配置装配，管理/Trace 控制器 |
| `im-gateway/` | 网关编排核心 — `ImGatewayServer` 连接管理、消息分发、心跳 |
| `im-protocol/` | 协议层 — `im-protocol-api` 接口 + `json` / `protobuf` 实现 |
| `im-transport/` | 传输层 — `im-transport-api` 接口 + `websocket` / `netty` 实现 |
| `im-codec/` | 编解码层 — 桥接协议与传输 |
| `im-router/` | 路由层 — `im-router-api` 接口 + `direct` / MQ 实现 |
| `im-registry/` | 注册中心 — `im-registry-api` + `redis` 实现 |
| `im-user/` | 用户认证 — JWT 签发/验证 |
| `im-message/` | 消息持久化、seqId 分配、离线拉取 |
| `im-common/` | 公共工具 — `Result<T>`, `BizException`, `ErrorCode` |
| `im-client-web/` | Vue 3 前端 SPA — ChatView / LoginView / TraceView |

## Commands

```bash
# 编译（跳过测试，项目无测试）
mvn clean package -DskipTests

# 开发环境启动（JSON + WebSocket + 直连路由）
mvn spring-boot:run -pl im-start

# 生产环境启动（Protobuf + Netty TCP + RocketMQ）
mvn spring-boot:run -pl im-start -Dspring-boot.run.profiles=prod

# 前端
cd im-client-web && npm run dev    # 开发
cd im-client-web && npm run build   # 构建
```

## Conventions

- **提交格式**: 中文 Conventional Commits — `feat:` / `fix:` / `docs:` / `refactor:` / `chore:` / `cleanup:` 前缀
- **包路径**: `com.miniim.*`，模块名即顶级包 (`com.miniim.gateway`, `com.miniim.transport`)
- **依赖注入**: 构造函数注入 + Lombok `@RequiredArgsConstructor`
- **SPI 机制**: 每层定义接口，`@ConditionalOnProperty("im.<layer>.type")` 选择实现 (`im.protocol.type` / `im.transport.type` / `im.router.type`)
- **分层隔离**: 所有层仅依赖 API 接口模块，不依赖具体实现
- **配置 profile**: `local`（gitignored, 含真实凭据） / `dev` / `prod`
- **无测试**: 项目 `src/test` 目录不存在，`-DskipTests` 是默认行为

## Watch out for

- **`application-local.yml` 已 gitignore** — 包含数据库/Redis 真实密码，不要误提交。开发用 `-Dspring-boot.run.profiles=dev,local`
- **无测试覆盖** — 修改前需手动验证；新增模块请补测试
- **日志目录** — `logs/` 和 `im-start/logs/` 都在 gitignore 外，`*.log` 本身被忽略
- **`temp_pua/`** — 根目录存在，用途不明，编辑前确认

## Notes

- 修改后端代码后帮我顺便重启后端服务
