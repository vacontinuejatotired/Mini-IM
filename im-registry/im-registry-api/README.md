# im-registry-api

服务注册发现接口，管理网关节点和用户在线状态的路由信息。

## 核心接口

| 接口/类 | 说明 |
|---|---|
| `ServiceRegistry` | 注册 SPI：register、deregister、lookup(userId)、heartbeat |
| `NodeInfo` | 节点信息：nodeId、host、port、transportType、userIds、lastHeartbeat |

## 核心方法

```java
// 查询用户连接在哪个网关节点
Optional<NodeInfo> lookup(Long userId);

// 更新用户与节点的绑定
void updateUserBinding(String nodeId, Long userId, boolean online);

// 节点心跳续期
void heartbeat(String nodeId);
```

## 使用场景

- 分布式模式下，Gateway-A 需要知道目标用户在 Gateway-B，才能跨节点路由
- 节点宕机后心跳超时，Registry 自动剔除，其他节点不再路由到该节点
