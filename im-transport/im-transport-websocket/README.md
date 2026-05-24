# im-transport-websocket

Spring WebSocket 传输层实现，适合浏览器端和快速开发调试。

## 内容

| 类 | 说明 |
|---|---|
| `WebSocketTransportServer` | TransportServer 的 WebSocket 实现，管理连接池和消息收发（`@Component`，`bindUser`/`unbindUser` 为 `public`） |
| `WsSession` | Session 实现，包装 Spring 的 `WebSocketSession` |
| `WebSocketTransportAutoConfiguration` | `im.transport.type=websocket` 时自动装配（默认） |

## 装配条件

```yaml
im.transport.type: websocket  # 默认值
```

## 帧类型判断

- 文本帧（payload 以 `{` 开头）→ TextMessage
- 二进制帧 → BinaryMessage（用于 Protobuf payload）

## 生命周期

```
连接建立 → onConnectionOpened(nativeSession)
认证通过 → bindUser(userId, sessionId)    ← Gateway 认证后调用
消息到达 → onMessage(sessionId, WebSocketMessage)
连接关闭 → onConnectionClosed(sessionId, closeStatus) → unbindUser(userId)
```
