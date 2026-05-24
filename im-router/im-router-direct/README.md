# im-router-direct

单机直连路由器，消息不走外部 MQ，直接在进程内传递。

## 内容

| 类 | 说明 |
|---|---|
| `DirectMessageRouter` | 仅回调 receiver（触发落库），发送由 Gateway 在 `onRoutedMessage` 中完成 |
| `DirectRouterAutoConfiguration` | `im.router.type=direct` 时自动装配（默认） |

## 装配条件

```yaml
im.router.type: direct  # 默认值
```

## 消息流

```
Gateway 收到消息
    │
    ▼
DirectMessageRouter.route(msg)
    │
    └─→ receiver.onReceive(msg)   ← 触发 MessageService.persist()

Gateway.onRoutedMessage()
    │
    └─→ codec.encode() → transportServer.sendToUser(toUid, payload)
         │
         ├─ 在线 → 直接推送
         └─ 离线 → 忽略（消息已落库）
```

Router 不再持有 TransportServer 引用，职责简化为"回调 receiver 完成业务处理"，发送逻辑统一由 Gateway 在 `onRoutedMessage` 中执行。

## 局限

仅适用于单机部署。多节点时必须切换为 `redis-pubsub` 或 `rocketmq` 模式。
