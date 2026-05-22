# im-protocol-api

协议层接口定义，声明消息序列化/反序列化的抽象规范。

## 核心接口

| 接口/类 | 说明 |
|---|---|
| `MessageProtocol` | 协议 SPI：`serialize(ImMessage) → byte[]`，`deserialize(byte[]) → ImMessage` |
| `ImMessage` | 通用消息对象（msgId, fromUid, toUid, seqId, sessionKey, content, type, timestamp） |
| `MessageType` | 消息类型枚举：AUTH, CHAT, ACK, PING, PONG, PULL, SYSTEM |
| `ProtocolType` | 协议类型枚举：JSON, PROTOBUF |

## 设计意图

- 所有上层模块（gateway、message）只依赖 `ImMessage` 和 `MessageProtocol` 接口
- 新增协议只需实现 `MessageProtocol`，上层代码零改动
