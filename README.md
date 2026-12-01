# Mini-IM

> 轻量级分布式即时通讯系统 — 学习、调试、二次开发友好的 IM 框架

---

## 项目定位

Mini-IM 是一个**面向学习与二次开发的即时通讯后端框架**，采用七层协议栈架构，核心设计理念是**每层面向接口编程，实现可插拔**。

它不是一个大而全的生产级 IM 产品，而是一个**清晰可读、可拆卸、可替换**的 IM 技术原型，适合：
- IM 系统架构学习者阅读源码理解设计
- 需要定制化 IM 能力的团队快速二次开发
- 面试准备、技术验证的参考实现

---

## 使用场景

| 场景 | 说明 |
|------|------|
| **私聊通讯** | 1 对 1 即时消息收发，支持在线实时推送与离线消息补偿 |
| **调试与追踪** | 内置消息全链路追踪面板（TraceView），每条消息的编解码、持久化、路由、投递状态一目了然 |
| **协议/传输层切换验证** | JSON ↔ Protobuf、WebSocket ↔ Netty TCP 一键切换，适合做序列化/传输层性能对比 |
| **架构学习** | 七层协议栈参考了计算机网络分层思想，是学习分层架构、SPI 机制、条件装配的落地范例 |
| **二次开发起点** | 单体架构、无测试负担、配置驱动切换，可在此基础上快速叠加群聊、文件传输、消息漫游等功能 |

---

## 已实现功能

### 核心通讯

| 功能 | 实现 |
|------|------|
| 用户注册/登录 | JWT 鉴权，密码 MD5 加密 |
| 1 对 1 实时消息 | WebSocket 长连接推送，消息延迟 < 10ms |
| 消息持久化 | MySQL 存储，Redis 分配会话内递增 seqId |
| 消息幂等 | `(sessionKey, fromUid, msg_id)` 唯一索引防重复 |
| 离线消息补偿 | 上线后自动拉取未读消息，推送到本地缓存 |
| 增量拉取 | 按 sessionKey + seqId 增量拉取历史消息 |
| 未读数 | Redis 实时未读数 + 30 天 TTL 防泄漏 |
| 已读回执 | 对方进入会话/收到消息时自动发送 READ，标记消息为"已读" |
| 消息状态 UI | 三态展示：发送中 → 已送达 → 已读 |
| 心跳保活 | 30 秒 PING/PONG，超时自动清理连接 |

### 架构特性

| 特性 | 实现 |
|------|------|
| 分层架构 | 7 层协议栈，每层有独立 API 模块 + 可切换实现 |
| 传输层可切换 | WebSocket（开发）↔ Netty TCP（生产），改配置即可 |
| 协议层可切换 | JSON（调试）↔ Protobuf（性能），改配置即可 |
| 路由层可切换 | 直连同步（单机）↔ RocketMQ（分布式），改配置即可 |
| 会话隔离 | Session 抽象层，网关不感知底层连接类型 |
| 配置驱动 | `im.*.type` 配置项选择各层实现，`@ConditionalOnProperty` 条件装配 |

### 调试能力

| 功能 | 实现 |
|------|------|
| 消息全链路追踪 | `MessageTracer` 在 Redis 中记录每条消息在各处理阶段的耗时和状态 |
| TraceView 调试面板 | Web 端可视化追踪查询，输入 msgId 查看完整时序图 |
| 最近消息面板 | 快速查看最近 N 条消息，点击一键查询追踪 |
| READ 追踪 | 已读回执处理链路完整追踪，CHAT 消息上追加"对方已读"事件 |
| 中文日志 | 关键节点中文日志，方便排障 |

### 前端

| 功能 | 实现 |
|------|------|
| 技术栈 | Vue 3 + Vite + Pinia + Element Plus + Dexie.js |
| 本地缓存 | IndexedDB 持久化，刷新不丢消息，降级 sessionStorage |
| 自动重连 | WebSocket 断线自动重连（最多 20 次），状态恢复 |
| 消息状态 | 实时展示"发送中 / 已送达 / 已读" |
| 联系人管理 | 本地联系人列表 + 陌生人自动添加 |
| 追踪面板 | 独立 TraceView 页面，时序图展示 + 耗时计算 |

---

## 技术栈

```
后端：Java 17 + Spring Boot 3.2.5 + Netty 4.1.112
序列化：JSON (dev) / Protobuf 3.25.3 (prod)
ORM：MyBatis-Plus 3.5.7
消息队列：RocketMQ 5.2.0（分布式路由）
注册中心：Redis / Nacos
前端：Vue 3 + Vite + Pinia + Element Plus + Dexie.js
```

---

## 快速体验

```bash
# 环境要求：JDK 17、MySQL（端口 3307）、Redis

# 1. 创建数据库
# 执行 im-start/src/main/resources/schema.sql

# 2. 配置数据库连接（推荐）
cp application.yml application-local.yml  # 编辑 local 配置中的数据库密码

# 3. 启动后端（开发模式：JSON + WebSocket + 直连路由）
mvn spring-boot:run -pl im-start

# 4. 启动前端（开发模式，端口 3000，代理到后端 8080）
npm --prefix im-client-web run dev

# 5. 打开浏览器访问 http://localhost:3000
```

---

## 架构总览

### 七层协议栈

参照计算机网络分层思想，自底向上 7 层：

```
┌─────────────────────────────────────────────┐
│  第 7 层 应用层                              │
│  用户管理、消息持久化、离线拉取               │
├─────────────────────────────────────────────┤
│  第 6 层 网关层                              │
│  连接管理、消息分发、心跳                     │
├─────────────────────────────────────────────┤
│  第 5 层 路由层                              │
│  消息路由到目标节点                           │
├─────────────────────────────────────────────┤
│  第 4 层 编解码层                            │
│  桥接协议与传输，序列化转换                   │
├─────────────────────────────────────────────┤
│  第 3 层 协议层                              │
│  消息对象 ↔ 字节流的序列化规范                │
├─────────────────────────────────────────────┤
│  第 2 层 传输层                              │
│  长连接管理、消息收发（WebSocket / Netty）    │
├─────────────────────────────────────────────┤
│  第 1 层 基础设施层                          │
│  通用工具 + 服务注册发现                     │
└─────────────────────────────────────────────┘
```

### 一条消息的完整旅程

```
用户 A 浏览器 → ws.send(JSON) → WebSocket 接入
    → Gateway 解码 → 鉴权 → 补充元数据
    → 持久化（Redis 分配 seqId + MySQL INSERT）
    → 回复 ACK 给发送方
    → 路由到接收方 → 编码 → 投递
    → 接收方浏览器渲染
```

---

## 模块结构

```
im-start/                 启动模块 + 控制器（TraceView 调试接口）
im-gateway/               网关编排核心（连接管理、消息分发）
im-protocol/              协议层（API + JSON + Protobuf 实现）
im-transport/             传输层（API + WebSocket + Netty 实现）
im-codec/                 编解码层（桥接协议与传输）
im-router/                路由层（API + 直连 + RocketMQ）
im-registry/              注册中心（API + Redis）
im-user/                  用户认证（JWT）
im-message/               消息持久化、seqId 分配、离线拉取
im-common/                公共工具（统一响应、业务异常）
im-client-web/            Vue 3 前端 SPA
```

---

## 配置切换示例

**application-dev.yml（开发环境）：**
```yaml
im:
  protocol:
    type: json        # JSON 文本协议，浏览器可直接查看
  transport:
    type: websocket   # Spring WebSocket，无需额外端口
  router:
    type: direct      # 直连路由，不依赖消息队列
  registry:
    type: redis       # Redis 注册中心
```

**application-prod.yml（生产环境）：**
```yaml
im:
  protocol:
    type: protobuf    # 二进制协议，高吞吐低延迟
  transport:
    type: netty       # Netty TCP，自定义长度帧
  router:
    type: rocketmq    # RocketMQ 分布式消息路由
  registry:
    type: nacos       # Nacos 注册中心
```

---

## 相关文档

| 文档 | 说明 |
|------|------|
| [CLAUDE.md](CLAUDE.md) | 架构详解 + 开发指南 |
| [doc/前端架构.md](doc/前端架构.md) | 前端架构设计 |
| [doc/消息状态流转参考.md](doc/消息状态流转参考.md) | 消息三态（发送中/已送达/已读）详解 |
| [doc/消息全链路跟踪.md](doc/消息全链路跟踪.md) | 消息追踪埋点说明 |
| [doc/已完成事项.md](doc/已完成事项.md) | 优化迭代记录 |
| [doc/待做优化.md](doc/待做优化.md) | 待优化事项清单 |

使用 `local` 配置时，请在启动前通过环境变量 `MINIIM_DB_PASSWORD` 设置本地数据库密码。
