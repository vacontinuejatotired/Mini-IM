# im-router-api

消息路由接口定义，负责将消息投递到目标用户所在的网关节点。

## 核心接口

| 接口/类 | 说明 |
|---|---|
| `MessageRouter` | 路由 SPI：`route(ImMessage)`，支持注册 `MessageReceiver` 回调 |
| `MessageReceiver` | 消息消费回调（MQ 模式下由 Router 回调 Gateway） |
| `RouteMode` | 路由模式：DIRECT, REDIS_PUBSUB, ROCKETMQ |
| `RouteResult` | 路由结果：success + detail |

## 三种模式

| 模式 | 适用场景 | 消息流 |
|---|---|---|
| DIRECT | 单机开发 | 内存直传 |
| REDIS_PUBSUB | 小规模分布式 | Gateway → Redis Channel → 目标 Gateway |
| ROCKETMQ | 生产环境 | Gateway → RocketMQ Topic → 目标 Gateway |

## 设计要点

- Router 不知道消息内容，只负责送达
- 目标用户离线时不报错 — 消息已落库，等上线补发
- MQ 模式下 Router 被动消费消息 → 回调 `MessageReceiver` → Gateway 推送
