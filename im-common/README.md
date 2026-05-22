# im-common

公共基础设施模块，所有其他模块的底层依赖。

## 内容

| 类 | 说明 |
|---|---|
| `Result<T>` | 统一 REST 响应体，code + message + data |
| `BizException` | 业务异常基类，带错误码 |
| `ErrorCode` | 错误码枚举（1000=系统, 2000=用户, 3000=消息, 4000=连接） |
| `Constants` | 全局常量（Redis Key 前缀、心跳参数、重试次数） |

## 依赖

- Spring Boot Starter（基础自动配置）
- Lombok
- Jackson Databind

## 约定

- 所有业务异常统一抛 `BizException`，调用方通过 `ErrorCode` 区分类型
- Redis Key 统一使用 `Constants` 中定义的前缀，避免硬编码
