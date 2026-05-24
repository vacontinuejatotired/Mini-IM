# im-transport-api

传输层接口定义，抽象底层连接管理（WebSocket / Netty / 未来 gRPC）。

## 核心接口

| 接口/类 | 说明 |
|---|---|
| `TransportServer` | 传输服务 SPI：`start()`、`shutdown()`、`sendTo()`、`sendToUser()`、`bindUser()`、`unbindUser()` |
| `Session` | 连接会话抽象：`sessionId`、`userId`、`isAuthenticated()`、`close()` |
| `MessageListener` | 消息回调：`onMessage(Session, byte[])` — Transport 收到数据后回调上层 |
| `TransportType` | 枚举：WEBSOCKET, NETTY |

## 关键设计

- `TransportServer.sendTo(sessionId, payload)` — 推送到指定会话
- `TransportServer.sendToUser(userId, payload)` — 推送到指定用户（内部查 sessionId）
- `TransportServer.bindUser(userId, sessionId)` — 绑定用户与连接（认证后调用）
- `TransportServer.unbindUser(userId)` — 解绑用户连接（下线时调用）
- Transport 不关心 payload 内容，由上层 Codec 负责编解码
- Session 屏蔽底层差异：WebSocket 的 `WebSocketSession` 和 Netty 的 `Channel` 对上透明
