# im-protocol-protobuf

Protobuf 协议实现，高性能二进制序列化。

## 内容

| 文件 | 说明 |
|---|---|
| `ProtobufMessageProtocol` | 骨架实现，标注 TODO 待 .proto 编译后补全 |
| `ProtobufProtocolAutoConfiguration` | `im.protocol.type=protobuf` 时自动装配 |
| `proto/message.proto` | 消息 Schema 定义 |

## 装配条件

```yaml
im.protocol.type: protobuf
```

## 使用前准备

1. 安装 protoc 编译器
2. 运行 `mvn protobuf:compile` 生成 `ChatMessage` Java 类
3. 在 `ProtobufMessageProtocol` 中补全 `ChatMessage ↔ ImMessage` 的转换逻辑

## 优势

- 体积比 JSON 小 60%~80%
- 适合 Netty 二进制帧传输
- 支持跨语言（Android、iOS、Go 服务端均可解析）
