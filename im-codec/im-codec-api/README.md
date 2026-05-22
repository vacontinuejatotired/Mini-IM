# im-codec-api

编解码桥接层接口，连接 Protocol 和 Transport 两层。

## 核心接口

| 接口 | 说明 |
|---|---|
| `MessageCodec` | `encode(Session, ImMessage) → byte[]`, `decode(Session, byte[]) → ImMessage` |

## 设计意图

```
Transport 层收到字节
        │
        ▼
   MessageCodec.decode()    ← 由具体的 Protocol 实现序列化格式
        │
        ▼
   ImMessage（业务对象）
        │
        ▼
     Gateway 处理
```

- 不同 [Protocol + Transport] 组合可以有不同的 Codec 策略
- 当前默认实现 `DefaultMessageCodec` 直接委托给 `MessageProtocol`，适配简单场景
- 复杂场景（如自定义帧头、压缩、加密）可替换 Codec 实现

## 依赖

- `im-protocol-api` — 需要 ImMessage 和 MessageProtocol
- `im-transport-api` — 需要 Session
