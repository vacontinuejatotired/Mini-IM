# im-gateway

IM 网关核心模块，是整个系统的"大脑"——连接生命周期管理、消息接收分发、心跳处理。

## 内容

| 类 | 说明 |
|---|---|
| `ImGatewayServer` | 网关核心：启动 Transport、注册 MessageListener、处理所有消息类型 |

## 依赖

**只依赖 API 接口，不依赖任何具体实现**：

```yaml
im-transport-api    → TransportServer, Session
im-protocol-api     → ImMessage, MessageType
im-codec-api        → MessageCodec
im-router-api       → MessageRouter
im-registry-api     → ServiceRegistry
im-user             → UserService（鉴权）
im-message          → MessageService（落库）
```

## 消息处理流程

```
Transport 收到字节
    │
    ▼
MessageListener.onMessage(session, payload)
    │
    ▼
MessageCodec.decode() → ImMessage
    │
    ▼
根据 MessageType 分发：
    ├── AUTH  → 验证 JWT → transportServer.bindUser(userId, sessionId) → 推送离线消息
    ├── CHAT  → persist() → ACK → route()
    ├── PING  → 回复 PONG
    └── PULL  → pullOffline() → 逐条推送
```

## 关键设计

- Gateway 不知道 Transport 是 WebSocket 还是 Netty（通过接口隔离）
- Gateway 不知道 Protocol 是 JSON 还是 Protobuf（通过 Codec 隔离）
- 新增消息类型只需加一个 case 分支和对应的 `MessageType` 枚举值
