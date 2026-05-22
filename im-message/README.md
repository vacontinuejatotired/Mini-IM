# im-message

消息服务模块，负责消息持久化、查询、离线补发和未读管理。

## 内容

| 类 | 说明 |
|---|---|
| `entity/Message` | 消息实体，映射 `message` 表 |
| `mapper/MessageMapper` | MyBatis-Plus Mapper，提供分页查询和离线消息查询 |
| `service/MessageService` | 核心服务：persist（落库+seqId）、pullHistory、pullOffline、markRead |

## 核心方法

| 方法 | 说明 |
|---|---|
| `persist(ImMessage)` | Redis 原子分配 seqId → MySQL 落库（唯一索引防重） → 更新未读数 |
| `pullHistory(sessionKey, lastSeqId, limit)` | 拉取会话历史消息 |
| `pullOffline(userId)` | 拉取未读消息（`is_read=0`） |
| `markRead(msgId)` | 标记单条已读 |
| `clearUnread(userId, fromUid)` | 清除会话未读数 |

## 依赖

- `im-common` + `im-protocol-api`（引用 ImMessage）
- MyBatis-Plus + MySQL
- Redis（seqId 自增 + 未读计数）
