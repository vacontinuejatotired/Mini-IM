# CLAUDE.md

本文件指导 Claude Code 在与此仓库协作时的行为。

## 构建与运行

```bash
# 编译（跳过测试）
mvn clean package -DskipTests

# 开发环境启动（JSON + WebSocket + 直连路由）
mvn spring-boot:run -pl im-start

# 生产环境启动（Protobuf + Netty TCP + RocketMQ）
mvn spring-boot:run -pl im-start -Dspring-boot.run.profiles=prod
```

环境要求：JDK 17、MySQL（端口 3307）、Redis。

---

## 前端

- **技术栈**：Vue 3 + Vite + Pinia + Element Plus + Dexie.js
- **架构文档**：[doc/前端架构.md](doc/前端架构.md)
- **消息缓存**：IndexedDB 持久化，页面刷新恢复，降级 sessionStorage
- **WebSocket 管理器**：ws/index.js，事件驱动，自动重连
- **开发模式**：`npm --prefix im-client-web run dev`（端口 3000，自动代理到后端 8080）
- **生产部署**：构建后复制到 `im-start/src/main/resources/static/`，由 Spring Boot 统一提供

---

## 总体架构：七层协议栈

参照计算机网络分层思想，将 IM 系统自底向上划分为 7 个层次，**每层面向接口编程，实现可插拔**。

```
┌─────────────────────────────────────────────────────────┐
│  第 7 层 应用层 (im-user / im-message)                  │
│  用户管理、消息持久化、离线拉取                          │
├─────────────────────────────────────────────────────────┤
│  第 6 层 网关层 (im-gateway)                            │
│  ImGatewayServer — 连接管理/消息分发/心跳                │
├─────────────────────────────────────────────────────────┤
│  第 5 层 路由层 (im-router-api / im-router-direct)      │
│  MessageRouter — 消息路由到目标节点                      │
├─────────────────────────────────────────────────────────┤
│  第 4 层 编解码层 (im-codec-api / im-codec-default)      │
│  MessageCodec — 桥接协议与传输，完成序列化转换           │
├─────────────────────────────────────────────────────────┤
│  第 3 层 协议层 (im-protocol-api / im-protocol-json     │
│  / im-protocol-protobuf)                                │
│  MessageProtocol — 消息对象 ↔ 字节流的序列化规范         │
├─────────────────────────────────────────────────────────┤
│  第 2 层 传输层 (im-transport-api / im-transport-       │
│  websocket / im-transport-netty)                        │
│  TransportServer + Session — 长连接管理、消息收发        │
├─────────────────────────────────────────────────────────┤
│  第 1 层 基础设施层 (im-common / im-registry)           │
│  通用工具 + 服务注册发现 (Redis/Nacos)                   │
└─────────────────────────────────────────────────────────┘
```

### 调度入口（im-start）

`MiniImApplication` 是唯一的启动入口，通过 `@Import` 将各层具体实现装配到一起。

```java
@Import({
    JsonProtocolAutoConfiguration.class,    // 协议
    WebSocketTransportAutoConfiguration.class, // 传输
    CodecAutoConfiguration.class,           // 编解码
    DirectRouterAutoConfiguration.class,    // 路由
    RedisRegistryAutoConfiguration.class,   // 注册中心
})
```

`application.yml` 中的 `im.*.type` 配置项控制各层选用哪个实现，实现类上标注 `@ConditionalOnProperty` 进行条件装配。

---

## 层间耦合详解

### 第 1 层 — 基础设施（与上层解耦）

| 模块 | 职责 |
|------|------|
| `im-common` | `Result<T>` 统一响应、`BizException` 业务异常、`ErrorCode` 错误码、`Constants` 常量 |
| `im-registry-api` | `ServiceRegistry` 接口：注册/发现/心跳 |
| `im-registry-redis` | 基于 Redis Hash + Set 的实现，节点 TTL 120s |

**耦合说明**：完全不依赖任何业务模块，被所有上层引用。

### 第 2 层 — 传输层（关键解耦点）

**API 接口** （`im-transport-api`）：

- `TransportServer` — 启动/关闭/发消息/绑定用户
- `Session` — 会话抽象（sessionId、userId、鉴权状态、lastHeartbeat）

**实现类**：

| 实现 | 适用场景 | 端口/路径 |
|------|----------|----------|
| `WebSocketTransportServer` | 开发环境，浏览器直连 | `/ws` (Spring WebSocket) |
| `NettyTransportServer` | 生产环境，高性能 TCP | 9090 (自定义长度帧协议) |

**耦合说明**：
- `ImGatewayServer` **只依赖** `TransportServer` 和 `Session` 两个接口，不感知底层是 WebSocket 还是 Netty
- `Session` **从 interface 重构为 abstract class**，公共字段（`sessionId`、`userId`、`authenticated`、`lastHeartbeat`、`attributes`）在父类收拢，子类只需实现 `isActive()` 和 `close()`
- `bindUser()` 在覆盖旧 session 时主动 `close()`，杜绝孤儿连接
- 更换传输层只需改 `im.transport.type` 配置，**零代码改动**

### 第 3 层 — 协议层（策略模式）

**API 接口** （`im-protocol-api`）：

- `MessageProtocol` — `serialize(ImMessage) → byte[]` / `deserialize(byte[]) → ImMessage`
- `ImMessage` — 通用消息模型
- `MessageType` — 消息类型枚举：`AUTH`, `CHAT`, `ACK`, `PING`, `PONG`, `PULL`, `SYSTEM`

**实现类**：

| 实现 | 序列化格式 | 适用场景 |
|------|-----------|----------|
| `JsonMessageProtocol` | JSON（文本） | 浏览器调试、开发环境 |
| `ProtobufMessageProtocol` | Protocol Buffers（二进制） | 生产环境、高吞吐 |

**耦合说明**：
- 协议层只负责序列化规范，**不关心**底层传输方式是 WebSocket 还是 TCP
- `ImMessage` 作为通用消息 DTO 贯穿全链路，各层统一使用

### 第 4 层 — 编解码层（桥接模式）

**API 接口** （`im-codec-api`）：

- `MessageCodec` — `encode(Session, ImMessage) → byte[]` / `decode(Session, byte[]) → ImMessage`

**实现** （`im-codec-default`）：

- `DefaultMessageCodec` — 自动适配当前选中的 Protocol，对上层屏蔽协议细节

**耦合说明**：
- Codec 是**协议层和传输层的桥梁**：`encode()` 需要知道 Session 来判断传输类型，`decode()` 需要知道协议类型来反序列化
- 网关层只调用 `messageCodec.encode/decode`，不直接操作 `MessageProtocol`

### 第 5 层 — 路由层（策略模式）

**API 接口** （`im-router-api`）：

- `MessageRouter` — `route(ImMessage) → CompletableFuture<RouteResult>`

**实现类**：

| 实现 | 路由方式 | 适用场景 |
|------|----------|----------|
| `DirectMessageRouter` | 同步回调 receiver | 单机部署、开发调试 |
| RocketMQ 实现 | 消息队列分发 | 分布式多节点 |

**耦合说明**：
- 路由层只负责将消息投递到目标节点，**不负责编码和推送**
- `DirectMessageRouter.route()` 回调 `ImGatewayServer.onRoutedMessage()`，由网关层完成编码 + 传输推送
- 从单机切换到分布式，只改配置 + 加 MQ 依赖，**网关层代码不动**

### 第 6 层 — 网关层（核心编排）

`ImGatewayServer` 是整个系统的**大脑**，承担：

1. **连接生命周期管理** — `@PostConstruct` 启动传输层，`@PreDestroy` 优雅关闭
2. **消息分发** — 根据 `MessageType` 分发到不同 handler：鉴权、聊天、心跳、拉取离线
3. **消息处理流水线**（以 CHAT 为例）：
   ```
   传输层原始字节 → decode → 设置 fromUid/sessionKey → 持久化(MySQL+Redis)
   → sendAck → route → onRoutedMessage → encode → sendToUser
   ```
4. **离线消息补偿** — 用户上线鉴权后异步推送离线消息，推送后批量标记已读
5. **心跳超时检测** — `HeartbeatCheckTask` 定时扫描并关闭僵死连接

**耦合说明**：
- 网关层**只依赖接口**（`TransportServer`、`MessageCodec`、`MessageRouter`、`ServiceRegistry`）
- 具体实现由 `im-start` 启动时注入，网关层完全不感知

### 第 7 层 — 应用层

| 模块 | 职责 | 关键类 |
|------|------|--------|
| `im-user` | 用户注册/登录、JWT 签发验证、在线状态管理 | `UserController`、`UserService`、`JwtUtil` |
| `im-message` | 消息落库、seqId 分配（Redis INCR）、未读数、离线拉取、已读标记 | `MessageService`、`MessageMapper` |
| `im-start` | 消息追踪查询接口、未读数清除接口 | `TraceController`、`UnreadController` |

**耦合说明**：
- 应用层模块被网关层直接调用（`userService.getUserIdFromToken()`、`messageService.persist()`）
- `MessageService` 只操作 `MessageMapper`（MySQL）和 `RedisTemplate`，不感知传输层

---

## 配置体系

```
application.yml         → 通用配置 + 默认值（默认 profile: local）
application-local.yml   → 本地覆盖配置（已 gitignore，含真实 IP/密码）
application-dev.yml     → 开发环境（JSON + WebSocket + Direct）
application-prod.yml    → 生产环境（Protobuf + Netty + RocketMQ）
```

**启动方式变化：** 默认 profile 改为 `local`，启动命令：
```bash
# 开发环境（加载本地覆盖配置）
mvn spring-boot:run -Dspring-boot.run.profiles=dev,local
```

| 配置项 | 开发环境(dev) | 生产环境(prod) |
|--------|-------------|---------------|
| `im.protocol.type` | json | protobuf |
| `im.transport.type` | websocket | netty |
| `im.router.type` | direct | rocketmq |
| `im.registry.type` | redis | nacos |

---

## 一条消息的完整旅程（时序）

```
用户A浏览器                         用户B浏览器
    │                                   │
    │ ① ws.send(JSON)                   │
    ▼                                   │
WebSocketTransportServer                 │
    │ ② onMessage(sessionId, bytes)     │
    ▼                                   │
ImGatewayServer                          │
    │ ③ decode → ImMessage              │
    │ ④ msg.setFromUid(session.userId)  │
    ▼                                   │
MessageService                           │
    │ ⑤ Redis INCR → 分配 seqId         │
    │ ⑥ MySQL INSERT → 持久化           │
    │ ⑦ 更新未读数                       │
    ▼                                   │
ImGatewayServer                          │
    │ ⑧ sendAck → 用户A收到 ✓          │
    │ ⑨ route() → DirectMessageRouter   │
    ▼                                   │
MessageRouter                            │
    │ ⑩ 回调 onRoutedMessage            │
    ▼                                   │
ImGatewayServer                          │
    │ ⑪ encode → byte[]                 │
    │ ⑫ sendToUser(toUid, bytes)        │
    ▼                                   │
WebSocketTransportServer ───────────► 用户B浏览器

**离线消息补偿（上线时）：**
```
用户A上线 → handleAuth → session.setAuthenticated()
→ bindUser() → close() 旧连接（如存在）
→ CompletableFuture.runAsync pushOfflineMessages()
   → pullOffline(userId) → encode → sendTo 逐条推送
   → markReadUpTo(userId, maxSeqId) 批量标记已读
```
```

---

## 面试重点设计决策

| 决策 | 实现方式 | 解决什么问题 |
|------|----------|-------------|
| **分层 SPI** | 每层定义接口，`@ConditionalOnProperty` 选择实现 | 传输层/协议层/路由层可随意组合切换 |
| **会话抽象** | `Session` 接口统一 WebSocket 和 Netty 差异 | 网关层零感知底层连接类型 |
| **消息幂等** | MySQL 唯一索引 `(session_key, from_uid, msg_id)` | 网络重发不会重复落库 |
| **seqId** | Redis `INCR` 原子递增 | 单会话内消息严格有序 |
| **离线消息** | MySQL 存储 + 上线后异步推送 + 批量标记已读 | 不丢失消息，不影响主流程性能 |
| **会话清理** | `bindUser()` 发现旧 session 主动 `close()` | 防止多设备登录产生孤儿连接 |
| **心跳检测** | `Session.lastHeartbeat` + `@Scheduled` 定时扫描 | 自动清理僵死连接，释放资源 |
| **未读数防御** | Redis Key 加 30 天 TTL 兜底 | 防止客户端未调用 clearUnread 时内存泄漏 |
| **日志体系** | Logback 异步 Appender (neverBlock=true) | 日志写入不阻塞业务线程 |

---

## 目录结构

```
im-start/                 → 启动模块 + 控制器（TraceController / UnreadController）
im-gateway/               → 网关编排核心
  ├── ImGatewayServer.java  → 消息分发、编排
  └── HeartbeatCheckTask.java → 心跳超时扫描
im-protocol/
  ├── im-protocol-api/     → 消息模型 + 序列化接口
  ├── im-protocol-json/    → JSON 序列化实现
  └── im-protocol-protobuf/ → Protobuf 序列化实现
im-transport/
  ├── im-transport-api/    → TransportServer + Session 接口
  ├── im-transport-websocket/ → Spring WebSocket 实现
  └── im-transport-netty/  → Netty TCP 实现
im-codec/
  ├── im-codec-api/        → MessageCodec 接口
  └── im-codec-default/    → 默认编解码实现
im-router/
  ├── im-router-api/       → MessageRouter 接口
  └── im-router-direct/    → 直连路由实现
im-registry/
  ├── im-registry-api/     → ServiceRegistry 接口
  └── im-registry-redis/   → Redis 注册中心实现
im-message/               → 消息持久化服务
im-user/                  → 用户认证服务
im-common/                → 公共工具类
```
agent每次执行完必须在结束对话时对我加一个称呼