# im-transport-netty

Netty 传输层实现，适合高并发生产环境。

## 内容

| 类 | 说明 |
|---|---|
| `NettyTransportServer` | TransportServer 的 Netty 实现，基于 NIO（`bindUser`/`unbindUser` 为 `public` `@Override`） |
| `NettySession` | Session 实现，包装 Netty `Channel` |
| `NettyTransportAutoConfiguration` | `im.transport.type=netty` 时自动装配 |

## 装配条件

```yaml
im.transport.type: netty
```

## 帧协议

采用 **LengthFieldBased** 帧解码：
- 4 字节长度前缀（大端序） + 数据体
- 最大帧长 64KB

```
┌────────────────┬──────────────┐
│  4 bytes len   │   payload    │
└────────────────┴──────────────┘
```

## 线程模型

- Boss 线程：1 个（接受连接）
- Worker 线程：4 个（读写处理）
- 通过构造函数可配置

## 启动

默认监听 `9090` 端口。配置示例：

```yaml
im:
  transport:
    type: netty
    netty:
      port: 9090
      boss-threads: 1
      worker-threads: 4
```
