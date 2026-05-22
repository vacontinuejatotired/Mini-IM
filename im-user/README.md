# im-user

用户服务模块，提供注册、登录、JWT 鉴权和在线状态管理。

## 内容

| 类 | 说明 |
|---|---|
| `entity/User` | 用户实体，映射 `user` 表 |
| `mapper/UserMapper` | MyBatis-Plus Mapper |
| `service/UserService` | 用户服务：register、login（返回 JWT）、validateToken、在线状态管理 |
| `util/JwtUtil` | JWT 工具：签发、解析、校验 |
| `controller/UserController` | REST 接口：`/api/user/register`、`/api/user/login` |

## API

| 接口 | 方法 | 请求体 | 返回 |
|---|---|---|---|
| `/api/user/register` | POST | `{username, password, nickname}` | `Result` |
| `/api/user/login` | POST | `{username, password}` | `Result<String>` (JWT) |

## 密码安全

密码使用 MD5 加盐后存储（生产环境应升级为 BCrypt）。

## 在线状态

- `setOnline(userId, nodeId)` → Redis `im:online:{userId}` = nodeId，TTL 5min
- `setOffline(userId)` → 删除 Redis Key
- `isOnline(userId)` → 检查 Key 是否存在
