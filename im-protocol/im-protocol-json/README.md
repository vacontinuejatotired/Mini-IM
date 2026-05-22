# im-protocol-json

JSON 协议实现，基于 Jackson。

## 内容

| 类 | 说明 |
|---|---|
| `JsonMessageProtocol` | 将 ImMessage 序列化为 JSON 字节，反序列化回来 |
| `JsonProtocolAutoConfiguration` | `im.protocol.type=json` 时自动装配（默认） |

## 装配条件

```yaml
im.protocol.type: json  # 默认值，可省略
```

## 行为

- 序列化：`ImMessage` → Jackson → UTF-8 字节数组
- 反序列化：UTF-8 字节数组 → Jackson → `ImMessage`
- WebSocket 下配合文本帧使用（payload 以 `{` 开头）
