# 好友系统设计文档

> **设计目标：** 为 Mini-IM 添加完整的社交关系链——支持通过 ID 加好友、好友申请/同意/拒绝、好友列表展示，参考 QQ 经典双标签布局。

**版本：** v1.0  
**状态：** 待实现  
**关联模块：** im-friend（新建）、im-user、im-gateway、im-client-web

---

## 1. 数据库设计

### 好友申请表 friend_request

```sql
CREATE TABLE IF NOT EXISTS `friend_request` (
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `from_uid`    BIGINT NOT NULL COMMENT '申请方',
    `to_uid`      BIGINT NOT NULL COMMENT '接收方',
    `remark`      VARCHAR(100) DEFAULT '' COMMENT '申请附言',
    `status`      TINYINT DEFAULT 0 COMMENT '0=待处理 1=已同意 2=已拒绝',
    `created_at`  DATETIME DEFAULT NOW(),
    `updated_at`  DATETIME DEFAULT NOW() ON UPDATE NOW(),
    UNIQUE KEY `uk_request` (`from_uid`, `to_uid`),
    KEY `idx_to_uid_status` (`to_uid`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

### 好友关系表 friend（对称双行设计）

```sql
CREATE TABLE IF NOT EXISTS `friend` (
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `user_id`     BIGINT NOT NULL COMMENT '用户ID',
    `friend_id`   BIGINT NOT NULL COMMENT '好友ID',
    `remark`      VARCHAR(50) DEFAULT '' COMMENT '好友备注/别名',
    `version`     INT DEFAULT 1 COMMENT '关系版本，解除重建后递增',
    `created_at`  DATETIME DEFAULT NOW(),
    `updated_at`  DATETIME DEFAULT NOW() ON UPDATE NOW(),
    UNIQUE KEY `uk_friend` (`user_id`, `friend_id`),
    KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

**设计决策：**
- 对称双行：A 和 B 成为好友后，插入 `(A, B)` 和 `(B, A)` 两行。查询好友时直接 `SELECT * FROM friend WHERE user_id = ?`，无需 OR 条件。
- `version` 字段：解除好友后删除行，重新加好友时 version 递增，用于追踪关系版本。
- 唯一约束 `uk_friend` 防止重复建立。

---

## 2. 后端 API 设计

### 2.1 REST 接口

| 方法 | 路径 | 请求体 | 说明 |
|------|------|--------|------|
| POST | `/api/friend/request` | `{toUid, remark?}` | 发送好友申请 |
| GET | `/api/friend/requests` | — | 查看收到的待处理申请 |
| POST | `/api/friend/accept` | `{requestId}` | 同意申请 |
| POST | `/api/friend/reject` | `{requestId}` | 拒绝申请 |
| GET | `/api/friend/list` | — | 获取好友列表 |
| GET | `/api/user/info?uid=X` | — | 按 ID 查询用户信息（搜索预览） |

所有接口均需 JWT 鉴权（JwtInterceptor 已拦截 `/api/**`），通过 `request.getAttribute("userId")` 获取当前用户。

### 2.2 好友申请业务逻辑（FriendService.sendRequest）

```
输入：currentUserId, toUid, remark
校验：
  1. toUid == null → PARAM_INVALID
  2. toUid.equals(currentUserId) → PARAM_INVALID "不能添加自己为好友"
  3. toUid 用户不存在 → USER_NOT_FOUND
  4. 查询 friend_request 已有记录:
     ├─ status=0（待处理）→ "已发送过申请"
     ├─ status=1（已同意）→ "你们已经是好友了"  
     └─ status=2（已拒绝）→ UPDATE status=0, remark, updated_at=NOW()
  5. 无记录 → INSERT
推送：
  → 如果 toUid 在线 → 发送 SYSTEM 消息 {type:"FRIEND_REQUEST", ...}
```

### 2.3 同意申请业务逻辑（FriendService.acceptRequest）

```
输入：currentUserId, requestId
校验：
  1. request 存在且 to_uid = currentUserId
  2. request.status = 0（待处理）
处理：
  1. UPDATE friend_request SET status=1
  2. INSERT INTO friend (user_id, friend_id) VALUES (A, B), (B, A)
推送：
  → fromUid 在线 → SYSTEM 消息 {type:"FRIEND_ACCEPTED", friendUid, friendNickname}
```

### 2.4 好友列表（含在线状态）

```java
public List<FriendVO> getFriendList(Long userId) {
    // 1. SELECT f.*, u.nickname, u.avatar FROM friend f
    //    JOIN user u ON f.friend_id = u.id
    //    WHERE f.user_id = #{userId}
    // 2. 对每个好友调用 userService.isOnline(friendId)
    // 3. 返回含 online 状态的 VO 列表
}
```

FriendVO 结构：
```java
class FriendVO {
    Long friendId;
    String nickname;
    String avatar;
    String remark;
    boolean online;
    LocalDateTime createdAt;
}
```

---

## 3. 实时通知架构

### 3.1 WebSocket SYSTEM 消息格式

复用已有的 `MessageType.SYSTEM`，消息 `content` 为 JSON 字符串：

```json
// 好友申请通知（→ 接收方）
{
    "type": "FRIEND_REQUEST",
    "requestId": 1,
    "fromUid": 123,
    "fromNickname": "张三"
}

// 好友申请通过通知（→ 申请方）
{
    "type": "FRIEND_ACCEPTED",
    "friendUid": 456,
    "friendNickname": "李四"
}
```

### 3.2 推送方式

`FriendService` 直接注入 `TransportServer` + `MessageCodec`，无需经过网关层：

```java
ImMessage msg = ImMessage.builder()
    .type(MessageType.SYSTEM)
    .content(jsonString)
    .build();
transportServer.sendToUser(targetUid, messageCodec.encode(null, msg));
```

**注意：** `MessageCodec.encode(null, msg)` 传 null session 是安全的——JSON 协议的 encode 实现不依赖 session。`sendToUser` 如果用户离线则静默丢弃。

---

## 4. 后端模块结构

### 4.1 新增模块 im-friend

```
im-friend/
├── pom.xml                              → 依赖: im-common, im-user, im-transport-api, im-codec-api
├── src/main/java/com/miniim/friend/
│   ├── entity/
│   │   ├── Friend.java                  @TableName("friend"), MyBatis-Plus + Lombok
│   │   └── FriendRequest.java           @TableName("friend_request")
│   ├── mapper/
│   │   ├── FriendMapper.java            extends BaseMapper<Friend>
│   │   └── FriendRequestMapper.java     extends BaseMapper<FriendRequest>
│   ├── service/
│   │   └── FriendService.java           好友申请+关系统一业务层
│   └── controller/
│       └── FriendController.java        @RestController @RequestMapping("/api/friend")
```

### 4.2 已有模块变更

| 模块 | 文件 | 变更 |
|------|------|------|
| 父 pom | `pom.xml` | 新增 `<module>im-friend</module>` |
| im-start | `schema.sql` | 追加 2 张建表语句 |
| im-user | `UserService.java` | 无变更（已有 `isOnline()` 方法可供复用） |
| im-gateway | `ImGatewayServer.java` | 无变更（FriendService 直连 TransportServer） |

---

## 5. 前端 UI 设计

### 5.1 侧边栏双 Tab 结构

`ChatView.vue` 重构侧边栏，拆为「会话」和「好友」两个 Tab：

```
┌──────────────────────────────┐
│  [用户卡片]                   │
│  [会话]  [好友]               │  ← el-tabs
├──────────────────────────────┤
│  按 Tab 切换内容               │
│                               │
│  会话 Tab: ContactPanel.vue   │
│  （现有逻辑，移除添加联系人功能） │
│                               │
│  好友 Tab: FriendPanel.vue    │
│  （新建组件）                   │
└──────────────────────────────┘
```

### 5.2 FriendPanel.vue 布局

```
┌──────────────────────────────┐
│  [输入ID/昵称搜索]  [添加好友] │
├──────────────────────────────┤
│  ◉ 新朋友 (待处理数)          │  ← 点击查看申请列表
│                              │
│  好友列表（按在线状态排序）      │
│  ┌──────────────────────────┐ │
│  │ 🟢 [头像] 张三   在线     │ │
│  │    备注：三哥            │ │
│  ├──────────────────────────┤ │
│  │ 🔴 [头像] 李四   离线     │ │
│  └──────────────────────────┘ │
└──────────────────────────────┘
```

### 5.3 添加好友 Dialog

- 输入：好友 ID（数字输入框，必填）
- 输入：申请附言（文本框，选填，最多 100 字）
- 步骤 1：输入 ID → 点击搜索 → 显示用户昵称/头像预览
- 步骤 2：确认 → 点击「发送申请」
- 校验：禁止添加自己（前端拦截 + 后端兜底）

### 5.4 新朋友 Dialog

- 顶部 Tab：「收到的申请」/「发出的申请」
- 收到的申请每项显示：申请人昵称、申请附言、时间
  - 操作：[接受] [拒绝] 按钮
  - 接受后自动移出列表 + 好友列表刷新
- 发出的申请每项显示：对方昵称、状态（等待验证/已同意/已拒绝）

### 5.5 前端文件变更

| 文件 | 操作 | 说明 |
|------|------|------|
| `ChatView.vue` | 修改 | 侧边栏加 Tab 切换 |
| `ContactPanel.vue` | 修改 | 作为「会话」Tab，移除添加联系人功能 |
| `FriendPanel.vue` | **新建** | 好友 Tab 全部内容 |
| `stores/chat.js` | 修改 | 新增好友相关状态 + actions |
| `api/friend.js` | **新建** | 好友 API 调用（request/accept/reject/list） |
| `ws/index.js` | 修改 | 处理 FRIEND_REQUEST / FRIEND_ACCEPTED 系统消息 |

### 5.6 状态管理（Pinia Store 变更）

```javascript
// stores/chat.js — 新增状态
state: {
  // ... 现有状态
  friendList: [],           // [{friendId, nickname, avatar, remark, online}]
  friendRequests: [],       // 收到的待处理申请
  friendRequestCount: 0,    // 新朋友未读数
}

actions: {
  // 新增
  async fetchFriendList() { ... },
  async fetchFriendRequests() { ... },
  async sendFriendRequest(toUid, remark) { ... },
  async acceptFriendRequest(requestId) { ... },
  async rejectFriendRequest(requestId) { ... },
  handleFriendEvent(msg) { ... },  // 处理 WebSocket SYSTEM 好友事件
}
```

---

## 6. 邀请流程完整时序

```
用户A                             用户B
  │                                 │
  │ POST /api/friend/request        │
  │ {toUid: B, remark: "你好"}      │
  │                                 │
  │ ← Result.ok()                   │
  │                                 │ ← WS: SYSTEM {FRIEND_REQUEST, A}
  │                                 │
  │                                 │ GET /api/friend/requests
  │                                 │ → 看到 A 的申请
  │                                 │
  │                                 │ POST /api/friend/accept
  │                                 │ {requestId: 1}
  │                                 │
  │ WS: SYSTEM {FRIEND_ACCEPTED, B} │ ← Result.ok()
  │                                 │
  │ GET /api/friend/list            │ GET /api/friend/list
  │ → B 在好友列表中                  │ → A 在好友列表中
```

---

## 7. 安全性考虑

| 风险 | 防御措施 |
|------|----------|
| 加自己为好友 | Frontend + Backend 双重校验 `toUid != currentUserId` |
| 重复申请 | 唯一约束 + 业务层三次判断（已有待处理/已是好友/重新发送） |
| 攻击者伪造 userId | JwtInterceptor 设置 `request.setAttribute("userId")`，不可伪造 |
| 未授权访问好友列表 | JwtInterceptor 拦截 `/api/**`，未登录返回 401 |
| 好友关系数据泄露 | 只能查自己的好友列表，无法遍历他人好友 |
| SQL 注入 | MyBatis-Plus 参数绑定，无拼接 SQL |

---

## 8. 验证方案

1. **启动服务**：`mvn spring-boot:run -pl im-start -Dspring-boot.run.profiles=dev,local`
2. **注册两个用户**：A 和 B
3. **A 搜索 B 的 ID**：`GET /api/user/info?uid=B` → 返回 B 的昵称和头像
4. **A 发送申请**：`POST /api/friend/request` → Result.ok()
5. **B 查看申请**：`GET /api/friend/requests` → 看到 A 的申请
6. **B 同意**：`POST /api/friend/accept` → Result.ok()
7. **A 看好友列表**：`GET /api/friend/list` → B 在列表中，online=true（如果 B 在线）
8. **前端验证**：双 Tab 切换、好友列表显示、在线状态指示器、申请处理
9. **边界用例**：重复申请 → "已发送过"；加自己 → 错误提示；拒绝后重新申请 → 正常