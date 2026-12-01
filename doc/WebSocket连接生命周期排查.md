# WebSocket 连接生命周期排查文档

> 对应待做优化 #34 — 连接建立到断开的全链路分析

---

## 架构概览

```
浏览器                          Spring Boot (8080)
┌─────────────┐               ┌──────────────────────────────────┐
│  ws/index.js │── WS /ws ──▶│  WebSocketConfig                 │
│  WSManager   │               │  → ImWebSocketHandler           │
│              │◀─────────────│      ├── afterConnectionEstablished
│  单例 singleton             │      ├── handleTextMessage       │
│  事件驱动                    │      ├── handleTransportError    │
│  Pinia 事件监听              │      └── afterConnectionClosed   │
└─────────────┘               │              │                   │
                              │              ▼                   │
                              │  WebSocketTransportServer        │
                              │  ┌──────────────────────────┐   │
                              │  │ sessions (ConcurrentHashMap) │   │
                              │  │ userSessionMap               │   │
                              │  │ messageListener → Gateway    │   │
                              │  └──────────────────────────┘   │
                              │              │                   │
                              │              ▼                   │
                              │  ImGatewayServer                 │
                              │  ┌──────────────────────────┐   │
                              │  │ handleAuth → setOnline    │   │
                              │  │ handleChat → persist+route│   │
                              │  │ handlePing → update heartbeat│ │
                              │  │ handlePull → sendPull 消息  │   │
                              │  │ onSessionClosed → setOffline│   │
                              │  └──────────────────────────┘   │
                              └──────────────────────────────────┘
```

---

## 连接建立流程

```
[前端]                               [后端]
  │                                     │
  │ new WebSocket('ws://host/ws')        │
  │─────────────────────────────────────▶│
  │                                     │ WebSocketConfig
  │                                     │ afterConnectionEstablished()
  │                                     │   → transportServer.onConnectionOpened()
  │                                     │     → new WsSession(session)
  │                                     │     → sessions.put(sessionId, wsSession)
  │                                     │     → log("onConnectionOpened")
  │◀────────────────────────────────────│ 101 WebSocket 握手完成
  │                                     │
  │ ws.onopen → _emit('connected')      │
  │                                     │
  │ _send({type:'AUTH', content:token})  │
  │─────────────────────────────────────▶│
  │                                     │ WebSocketTransportServer.onMessage()
  │                                     │   → messageListener.onMessage()
  │                                     │   → ImGatewayServer.onMessage()
  │                                     │     → decode → handleMessage()
  │                                     │     → AUTH → handleAuth()
  │                                     │       → jwtUtil.validateToken()
  │                                     │       → session.setAuthenticated(userId)
  │                                     │       → bindUser(userId, sessionId)
  │                                     │       → setOnline(userId, "local")
  │                                     │       → sendAck()
  │                                     │       → runAsync(pushOfflineMessages)
  │                                     │
  │◀────────────────────────────────────│ ACK 消息
  │                                     │
  │ _handleMessage → type=ACK           │
  │ setAuthenticated()                  │
  │   → _startPing()                    │
  │   → _emit('authenticated')          │
  │     → chat.js: 加载缓存 + sendPull  │
  │                                     │
  │ _startPing()                        │
  │ → setInterval 30s 发送 PING         │
```

## 心跳机制

```
[前端]                               [后端]
  │                                     │
  │ 每 30s: _send({type:'PING'})        │
  │─────────────────────────────────────▶│
  │                                     │ handlePing()
  │                                     │   → session.setLastHeartbeat(now)
  │                                     │   → 回复 PONG
  │◀────────────────────────────────────│
  │                                     │
  │                                     │ HeartbeatCheckTask
  │                                     │ 每 30s 扫描所有已认证 session
  │                                     │ 判断: now - lastHeartbeat > 90s
  │                                     │ 超时 → session.close()
  │                                     │       → onConnectionClosed()
  │                                     │       → onSessionClosed()
  │                                     │       → setOffline(userId)
```

---

## 连接断开的六大可能原因

### 1. 心跳超时（90s 无 PING）

| 条件 | 行为 |
|------|------|
| 前端 PING_INTERVAL = 30s | 正常情况心跳间隔 |
| HeartbeatCheckTask 每 30s 扫描 | 超时阈值 90s = Constants.HEARTBEAT_TIMEOUT |
| 浏览器休眠/降频 | setInterval 可能被延迟 → PING 超时 |

**排查方式**：后端日志搜 `Heartbeat timeout: closing session`。

---

### 2. 后端主动关闭（sendError + session.close）

以下情况会调用 `session.close()`：

| 触发点 | 条件 |
|--------|------|
| `handleAuth()` catch 块 | Token 无效或抛异常 |
| `handleAuth()` 内部 | `userService.getUserIdFromToken()` 返回 null |
| `sendError()` → 后端主动关闭 | 仅 AUTH 失败 |

**排查方式**：后端日志搜 `Auth error for session`。

---

### 3. 容器/框架异常关闭

Spring WebSocket 的 `TextWebSocketHandler` 默认：

- 不处理 `PongMessage`（浏览器 WebSocket 协议层帧）→ 可能抛出 `DispatchException`
- 任何 handler 未捕获的异常 → 容器关闭连接

**已修复**：`WebSocketConfig.java` 添加了 `handlePongMessage()` 空实现，防止 PONG 帧导致的异常断连。

**排查方式**：后端日志搜 `Transport error` 或 `DispatchException`。

---

### 4. 浏览器端异常

| 场景 | 浏览器行为 |
|------|-----------|
| 页面切后台 / 标签页休眠 | 部分浏览器（Safari/Chrome 移动端）暂停 setInterval → PING 停发 → 服务端超时 |
| 网络切换（WiFi → 4G） | WebSocket 断开 → onclose 触发 → 自动重连 |
| 内存不足 | 浏览器主动关闭 WebSocket |

**前端已加**：`onclose` 日志打印 `code` / `reason` / `wasClean`。

**Close Code 对照表**：

| code | 含义 | 排查方向 |
|------|------|---------|
| 1000 | 正常关闭 | 用户主动登出 |
| 1001 | 页面关闭/跳转 | 导航离开页面 |
| **1006** | **异常断开** | **服务端异常 / 网络中断 / 看服务端日志** |
| 1009 | 消息太大 | payload 超过帧大小限制 |

---

### 5. 旧连接被新连接替换

```
1. 用户刷新页面
2. 新 WebSocket 连接建立 → onConnectionOpened()
3. 新连接 AUTH → handleAuth() → bindUser(userId, newSessionId)
4. bindUser() 发现旧 session → sessions.remove(oldSessionId) → oldSession.close()
5. 旧 session 的 onConnectionClosed() 触发
   → sessions.remove() 返回 null（已移除）
   → 走到 else 分支 → "未绑定用户或已提前移除"
```

这是**正常行为**，不是 bug。旧连接被新连接替换时不会触发 `onSessionClosed`（因为用户仍在线上）。

**注意**：如果 `bindUser` 和旧 `onConnectionClosed` 之间有竞态，可能出现：
- 旧 `onConnectionClosed` 中的 `condition.sessionId.equals(currentSessionId)` = true
- 误调用 `messageListener.onSessionClosed()` → `setOffline()`
- 然后新连接才完成认证 → `setOnline()`

这个窗口期极短（微秒级），但可能导致瞬时的"在线→离线→在线"翻转。

---

### 6. 前端重连逻辑

```
ws.onclose
  → _emit('disconnected') → chat.js 更新连接状态
  → _scheduleReconnect()
    → 等待 3 秒
    → reconnectCount++
    → 如果 >= 20 次 → _emit('reconnect_failed')
    → 否则 _doConnect() → 重新建立连接
```

---

## 排查步骤

### 当连接断开时

1. **看浏览器控制台** — `[WS] 连接关闭: code=xxx`
   - **1006** → 看服务端日志
   - 其他 → 看具体含义

2. **看服务端日志** — 按以下关键词搜索：
   - `Heartbeat timeout` — 心跳超时（见原因 1）
   - `Transport error` — 框架异常（见原因 3）
   - `Auth error` — 认证失败（见原因 2）
   - `onConnectionClosed` — 连接正常关闭

3. **复现步骤**
   - 保持页面打开，观察控制台
   - 切后台 → 过 2 分钟切回来，看是否断开
   - 保持前后端都在前台，看是否断开

### 常见模式

| 现象 | 最可能原因 |
|------|-----------|
| 刚好 90s 断开 | 心跳超时（PING 没发出去） |
| 几十秒随机断开，code=1006 | 容器异常 / PONG 帧问题 |
| 切后台回来断开 | 浏览器节流 setInterval |
| code=1000 正常 | 登出或页面关闭 |
