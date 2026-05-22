# im-codec-default

默认编解码实现。

## 内容

| 类 | 说明 |
|---|---|
| `DefaultMessageCodec` | 将编解码委托给注入的 `MessageProtocol` |
| `CodecAutoConfiguration` | 在 Protocol 自动配置完成后装配 |

## 行为

```
encode(message) → protocol.serialize(message)
decode(payload) → protocol.deserialize(payload)
```

协议切换时（json ↔ protobuf），Codec 自动跟随，无需任何改动。

## 扩展方向

如需自定义 Codec（如添加压缩、加密），新建模块实现 `MessageCodec` 接口即可替换。
