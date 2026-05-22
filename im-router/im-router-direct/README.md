# im-router-direct

单机直连路由器，消息不走外部 MQ，直接在进程内传递。

## 内容

| 类 | 说明 |
|---|---|
| `DirectMessageRouter` | 先回调 receiver（触发落库），再通过 Transport 直接推送给目标 |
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
    ├─→ receiver.onReceive(msg)   ← 触发 MessageService.persist()
    │
    └─→ transportServer.sendToUser(toUid)
         │
         ├─ 在线 → 直接推送
         └─ 离线 → 忽略（消息已落库）
```

## 局限

仅适用于单机部署。多节点时必须切换为 `redis-pubsub` 或 `rocketmq` 模式。
