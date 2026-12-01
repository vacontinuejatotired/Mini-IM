# Controller 层统一重构方案

> 目标：消除 `HttpServletRequest` 在 Controller 中的直接使用、完善拦截器职责、引入线程上下文。

---

## 现状问题

### 1. Controller 直接拿 `HttpServletRequest`

| 文件 | 行 | 问题 |
|------|----|------|
| `TraceController.getTrace()` | 28 | `(@PathVariable msgId, **HttpServletRequest request**)` — 仅为了取 `request.getAttribute("userId")` |
| `UnreadController.clearUnread()` | 29 | `(@RequestParam Long fromUid, **HttpServletRequest request**)` — 同上 |
| `GlobalExceptionHandler` | 20/29/37 | 每个方法签名都带 `HttpServletRequest`，仅用 `request.getRequestURI()` 打日志 |

`HttpServletRequest` 是 Servlet 容器的原生对象，Controller 层直接依赖它意味着：
- 单元测试困难（需 Mock 整个 Request 对象）
- 签名冗余，业务意图不清晰
- 与 WebFlux / 其他传输方式耦合

### 2. 拦截器职责越界 + 配置不完整

**`JwtInterceptor`** 做了三件事，违反了单一职责：

```java
// 职责 1: 校验 Token ✓（拦截器该做的）
if (token == null || !jwtUtil.validateToken(token)) { ... }

// 职责 2: 直接写 HTTP 响应体 ✗（应是 GlobalExceptionHandler 的职责）
response.getWriter().write("{\"code\":...}");

// 职责 3: 把 userId 塞进 request attribute ✗（应通过上下文传递）
request.setAttribute("userId", userId);
```

**路径排除策略不一致**：

```
.addPathPatterns("/api/**")
.excludePathPatterns(
    "/api/user/register",       // 注册无需登录 ✓
    "/api/user/login",          // 登录无需登录 ✓
    "/api/trace/**"             // TraceController 被完全排除 ✗
)
```

`/api/trace/**` 被整体排除，但 `TraceController` 中注释了一段 JWT 校验代码——说明原始作者也认为这里需要鉴权，只是拦截器配置和手动校验两头都没做干净。

### 3. 没有线程上下文

`search_content` 确认：`ThreadLocal` / `UserContext` / `RequestContext` / `SecurityContext` 均不存在。

当前 userId 通过 `request.setAttribute("userId", userId)` 传递，意味着：

| 场景 | 能否获取 userId | 原因 |
|------|:---:|------|
| Controller 方法内 | ✅ | `(Long) request.getAttribute("userId")` |
| Service 层 | ❌ | 拿不到 request 对象 |
| `@Async` 异步方法 | ❌ | 新线程无 request 属性 |
| `ImGatewayServer` (Netty 线程) | ❌ | 非 HTTP 线程 |
| `@Scheduled` 定时任务 | ❌ | 无 HTTP 请求上下文 |

---

## 设计方案

### 核心思路

```
┌──────────────────────────────────────────────────────────────────┐
│  Filter Chain 顺序                                                 │
│                                                                   │
│  SecurityConfig (CORS + CSRF 放行)                                 │
│      ↓                                                            │
│  UserContextFilter (NEW) — 请求结束时清理 ThreadLocal（入口防御清空）│
│      ↓                                                            │
│  JwtInterceptor (重构) — 验证通过 → UserContext.setUserId()        │
│                        验证失败 → 抛 UnauthException               │
│      ↓                                                            │
│  UserIdArgumentResolver (NEW) — 自动注入 @UserId Long userId       │
│      ↓                                                            │
│  Controller                                                        │
│    @GetMapping("/{msgId}")                                         │
│    public Result<TraceResult> getTrace(@PathVariable msgId,        │
│                                        **@UserId Long userId**)    │
│      ↑ 不再出现 HttpServletRequest                                 │
│                                                                   │
│  Service 层                                                        │
│    UserContext.getUserId()  // 随处可调                             │
│                                                                   │
│  请求结束 → UserContextFilter 的 finally 中 UserContext.clear()    │
└──────────────────────────────────────────────────────────────────┘
```

### 新增组件

#### ① `UserContext` — 线程上下文

**位置**: `im-common/src/main/java/com/miniim/common/context/UserContext.java`

```java
package com.miniim.common.context;

/**
 * 当前请求的用户上下文（基于 ThreadLocal）。
 * 在 Web 请求线程中由拦截器填充，请求结束后由 Filter 清理。
 *
 * <p>Service 层可直接调用 UserContext.getUserId() 获取当前登录用户，
 * 无需 Controller 显式传递。
 */
public class UserContext {
    private static final ThreadLocal<Long> userIdHolder = new ThreadLocal<>();

    public static void setUserId(Long userId) {
        userIdHolder.set(userId);
    }

    public static Long getUserId() {
        return userIdHolder.get();
    }

    public static void clear() {
        userIdHolder.remove();
    }
}
```

**为什么放 `im-common`**：`UserContext` 被所有模块依赖（Service 层、Gateway 层都可能调用），只有 `im-common` 在依赖树中处于最底层。

#### ② `UnauthException` — 未认证异常

**位置**: `im-common/src/main/java/com/miniim/common/exception/UnauthException.java`

复用已有的 `BizException` 体系（`im-common` 中已有 `ErrorCode.USER_NOT_LOGIN`）：

```java
package com.miniim.common.exception;

import com.miniim.common.BizException;
import com.miniim.common.ErrorCode;

/**
 * 未登录/Token 无效，由 JwtInterceptor 抛出，GlobalExceptionHandler 统一处理。
 */
public class UnauthException extends BizException {
    public UnauthException() {
        super(ErrorCode.USER_NOT_LOGIN);
    }
}
```

> **编译依赖**：此构造器调用 `BizException(int code, String message)`，需确认 `BizException` 存在该构造器。若当前只有 `BizException(String message)`，需在 `BizException` 中补充或改为 `new BizException(ErrorCode.USER_NOT_LOGIN)` 形式复用已有的工厂构造。

#### ③ `@UserId` 注解 + `UserIdArgumentResolver`

**注解位置**: `im-start/src/main/java/com/miniim/annotation/UserId.java`

```java
package com.miniim.annotation;

import java.lang.annotation.*;

/**
 * 标注在 Controller 方法参数上，由 UserIdArgumentResolver 自动注入当前登录用户 ID。
 *
 * <pre>{@code
 * @GetMapping("/profile")
 * public Result<?> getProfile(@UserId Long userId) {
 *     return userService.getProfile(userId);
 * }
 * }</pre>
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface UserId {}
```

**解析器位置**: `im-start/src/main/java/com/miniim/config/UserIdArgumentResolver.java`

```java
package com.miniim.config;

import com.miniim.annotation.UserId;
import com.miniim.common.context.UserContext;
import com.miniim.common.exception.UnauthException;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

public class UserIdArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(UserId.class)
                && (parameter.getParameterType().equals(Long.class)
                    || parameter.getParameterType().equals(long.class));
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new UnauthException();
        }
        return userId;
    }
}
```

#### ④ `UserContextFilter` — ThreadLocal 清理过滤器

**位置**: `im-start/src/main/java/com/miniim/config/UserContextFilter.java`

```java
package com.miniim.config;

import com.miniim.common.context.UserContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 确保每个请求结束后清理 UserContext，防止 ThreadLocal 内存泄漏。
 * 必须位于 JwtInterceptor 之前（Ordered.HIGHEST_PRECEDENCE）。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UserContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        UserContext.clear(); // 入口防御性清空，防止线程池复用残留
        try {
            chain.doFilter(request, response);
        } finally {
            UserContext.clear();
        }
    }
}
```

### 重构组件

#### ⑤ `JwtInterceptor` — 精简职责

**改动要点**（对照现有代码逐条）：

| 当前行为 | 重构后 |
|----------|--------|
| `response.getWriter().write(json)` | → 抛 `UnauthException` |
| `request.setAttribute("userId", userId)` | → `UserContext.setUserId(userId)` |
| 自行拼接 JSON 字符串 | → 由 `GlobalExceptionHandler` 统一序列化 |

```java
@Component
@RequiredArgsConstructor
public class JwtInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String token = extractToken(request);
        if (token == null || !jwtUtil.validateToken(token)) {
            throw new UnauthException();  // GlobalExceptionHandler 统一处理
        }

        Long userId = jwtUtil.getUserIdFromToken(token);
        if (userId == null) {
            throw new UnauthException();  // token 有效但缺失 userId，同样视为未认证
        }
        UserContext.setUserId(userId);
        return true;
    }

    private String extractToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        return null;
    }
}
```

#### ⑥ `WebMvcConfig` — 注册新组件 + 修复路径排除

```java
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/user/register",
                        "/api/user/login"
                        // "/api/trace/**" 已移除 — Trace 也需要鉴权
                );
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new UserIdArgumentResolver());
    }
}
```

#### ⑦ `GlobalExceptionHandler` — 移除 HttpServletRequest + 处理 UnauthException

```java
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 未认证/Token 无效 */
    @ExceptionHandler(UnauthException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Result<?> handleUnauth(UnauthException e) {
        return Result.fail(e.getCode(), e.getMessage());
    }

    /** 业务异常 */
    @ExceptionHandler(BizException.class)
    public Result<?> handleBizException(BizException e) {
        log.warn("BizException [{}] {}", e.getCode(), e.getMessage());
        return Result.fail(e.getCode(), e.getMessage());
    }

    /** 参数校验失败 */
    @ExceptionHandler({MissingServletRequestParameterException.class,
                        MethodArgumentTypeMismatchException.class,
                        IllegalArgumentException.class})
    public Result<?> handleParamException(Exception e) {
        log.warn("Param error: {}", e.getMessage());
        return Result.fail(1001, "参数无效: " + e.getMessage());
    }

    /** 兜底：未预期的异常 */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<?> handleUnknownException(Exception e) {
        log.error("Unknown error: {}", e.getMessage(), e);
        return Result.fail(1000, "系统内部错误");
    }
}
```

> 移除全部 `HttpServletRequest` 参数。URI 日志不再由 ExceptionHandler 记录——需要时可在 Filter 层统一记录，不重复。

### Controller 签名改造对比

**TraceController**:

```diff
- public Result<TraceResult> getTrace(@PathVariable String msgId, HttpServletRequest request) {
+ public Result<TraceResult> getTrace(@PathVariable String msgId, @UserId Long userId) {
-     Long currentUserId = (Long) request.getAttribute("userId");
-     // ... 注释掉的权限校验 ...
+     // userId 已由 @UserId 注入
+     TraceResult trace = messageTracer.getTrace(msgId);
+     if (trace == null) { return Result.fail(...); }
+     // 恢复权限校验：只能查自己相关消息（403 走 BizException → GlobalExceptionHandler）
+     if (!userId.equals(trace.fromUid()) && !userId.equals(trace.toUid())) {
+         throw new BizException(ErrorCode.USER_NOT_FOUND.getCode(), "无权查看此消息的追踪信息");
+     }
      return Result.ok(trace);
  }
```

**UnreadController**:

```diff
- public Result<?> clearUnread(@RequestParam Long fromUid, HttpServletRequest request) {
+ public Result<?> clearUnread(@RequestParam Long fromUid, @UserId Long userId) {
-     Long currentUserId = (Long) request.getAttribute("userId");
-     if (currentUserId == null) { return Result.fail(401, "未认证"); }
-     messageService.clearUnread(currentUserId, fromUid);
+     messageService.clearUnread(userId, fromUid);
      return Result.ok();
  }
```

---

## 涉及文件清单

| # | 文件 | 操作 | 风险 |
|---|------|------|------|
| 1 | `im-common/.../context/UserContext.java` | **新建** | 低 |
| 2 | `im-common/.../exception/UnauthException.java` | **新建** | 低 |
| 3 | `im-start/.../annotation/UserId.java` | **新建** （注解） | 低 |
| 4 | `im-start/.../resolver/UserIdArgumentResolver.java` | **新建** | 低 |
| 5 | `im-start/.../filter/UserContextFilter.java` | **新建** | 低 |
| 6 | `im-start/.../interceptor/JwtInterceptor.java` | **重构** | 中 — 注意 response 写法的替换 |
| 7 | `im-start/.../config/WebMvcConfig.java` | **修改** | 低 — 加 resolver + 改 exclude |
| 8 | `im-start/.../handler/GlobalExceptionHandler.java` | **修改** | 低 — 移除全部 HttpServletRequest 参数 |
| 9 | `im-start/.../controller/TraceController.java` | **修改** | 低 — 签名替换 |
| 10 | `im-start/.../controller/UnreadController.java` | **修改** | 低 — 签名替换 |
| 11 | `im-start/pom.xml` | **修改** | 低 — 显式添加 im-common 依赖 |

> `UserController` 无需修改 —— 注册/登录接口不走拦截器。

---

## 影响范围 & 注意事项

### 编译/依赖

- `UserContext` + `UnauthException` 放入 `im-common` → 所有模块自动可引用（已在根 `pom.xml` 的管理范围内）
- 新增的文件无额外第三方依赖（仅用 JDK + Spring 已存在的依赖）
- `im-start/pom.xml` 需显式添加 `im-common` 依赖（当前靠 `im-start → im-gateway → im-user → im-common` 三级传递，不够健壮）：

### 向后兼容

- 已有调用 `request.getAttribute("userId")` 的代码会编译失败（这正是目的——强制迁移）。IDE 会提示修改为 `UserContext.getUserId()` 或 `@UserId`
- 如果某个第三方库或遗留代码仍需走 `request.getAttribute`，可保留但标记 `@Deprecated`

### 异步线程的上下文传播

本次方案仅覆盖 **同步 HTTP 请求线程**。异步场景的处理方式：

| 场景 | 方案 | 本版本是否覆盖 |
|------|------|:---:|
| 同一请求线程内 Service 调用 | `UserContext.getUserId()` 直接使用 | ✅ |
| `@Async` 方法 | 手动 capture userId 传入方法参数 | ❌ 后续优化 |
| `CompletableFuture` 回调 | 在 `thenApply` 前 capture | ❌ 后续优化 |
| `@Scheduled` 定时任务 | 无 HTTP 上下文，任务本身知道业务 userId | ❌ 不适用 |

如果需要异步传播，可后续将 `ThreadLocal` 替换为 `InheritableThreadLocal`（对线程池不安全，需配合 `TransmittableThreadLocal`），本次不引入。

### Service 层隐式依赖约定

`UserContext.getUserId()` 在 Service 层随处可用，但这是**隐式依赖**——方法签名看不出依赖调用者身份，单元测试需要额外 setup。约定如下：

- **Controller → Service 的调用**：统一通过 `@UserId` 注入后显式传参，Service 方法签名携带 `userId` 参数
- **Service 内部深链调用**（ServiceA → ServiceB → ServiceC 的调用链中，中间层不需要 userId 但最深层需要）：允许使用 `UserContext.getUserId()`，但必须在方法注释中标注 `<!-- 依赖 UserContext -->`
- **严禁**在异步线程（`@Async`、`CompletableFuture`）中调用 `UserContext.getUserId()`，必须提前 capture userId 通过参数传递

> 这一约定与 ThreadLocal 的设计取舍一致：**显式优于隐式**，隐式仅用于避免"透传参数穿越多层无关中间层"的样板代码。

### Gateway 模块的特殊性

`ImGatewayServer` 不在 HTTP 请求线程中运行，不走 `JwtInterceptor`。用户在 WebSocket 握手时已通过 JWT 鉴权（`handleAuth()` 中有完整的 token 校验逻辑），`UserContext` 对其不生效——这是合理的，Gateway 有自己的 `Session` 对象持有用户身份，不需要混用 HTTP 上下文。

---

## 待做优化（低优先级，不阻塞本轮合并）

### 1. GlobalExceptionHandler 恢复请求路径日志

`Code Review` 发现：`GlobalExceptionHandler` 的 `BizException` / `MethodArgumentTypeMismatchException` / `Exception` 三个 handler 移除了 `HttpServletRequest request` 参数后，日志中不再记录请求 URI：

```java
// 当前（缺 URI）：
log.warn("BizException [{}] {}", e.getCode(), e.getMessage());

// 建议（保留 URI，ExceptionHandler 属基础设施层，不受"Controller 消除 Servlet 依赖"约束）：
log.warn("BizException [{}] {} — URI={}", e.getCode(), e.getMessage(), request.getRequestURI());
```

### 2. JwtInterceptor.preHandle 补回 `throws Exception`

当前签名丢了 `throws Exception`，与 `HandlerInterceptor` 接口定义不一致。虽然 `UnauthException` 是 RuntimeException 无需声明，但将来若加入受检异常操作（文件 IO、网络调用）需改签名才能编译：

```java
// 当前：
public boolean preHandle(..., Object handler) { ... }

// 建议：补回 throws Exception
public boolean preHandle(..., Object handler) throws Exception { ... }
```

### 3. JwtInterceptor.extractToken 恢复方法级注释

当前 `extractToken` 方法没有注释。虽然逻辑简单（从 Authorization header 提取 Bearer token），但方法级说明"从请求头中提取 JWT 令牌"有助于阅读和维护，建议补回。

### 4. @UserId 注解移入 im-common

当前在 `im-start/src/main/java/com/miniim/annotation/UserId.java`，仅依赖 `java.lang.annotation.*`，放在 `im-common` 更合理——未来若其他模块需要标注 Controller 参数，无需依赖 `im-start`。当前项目中所有 Controller 在 `im-start`，短期无影响。
