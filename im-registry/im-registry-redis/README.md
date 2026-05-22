# im-registry-redis

基于 Redis 的服务注册实现。

## 内容

| 类 | 说明 |
|---|---|
| `RedisServiceRegistry` | 用 Redis Hash/Set/String 实现节点注册和用户定位 |
| `RedisRegistryAutoConfiguration` | `im.registry.type=redis` 时自动装配（默认） |

## Redis Key 设计

| Key | 类型 | 说明 |
|---|---|---|
| `im:node:{nodeId}` | Hash | 节点信息（host, port, lastHeartbeat 等），TTL 120s |
| `im:online:{userId}` | String | userId → nodeId 映射，TTL 24h |
| `im:nodes` | Set | 所有节点 ID 集合 |

## 装配条件

```yaml
im.registry.type: redis  # 默认值
```

## 心跳机制

- 每次 `heartbeat()` 更新 `lastHeartbeat` 并续期 TTL
- 120s 内无心跳 → Key 自动过期 → 节点被视为离线
- 其他节点通过 `getAllNodes()` 只能看到活跃节点
