package com.miniim.common.context;

/**
 * 当前请求的用户上下文（基于 ThreadLocal）。
 * 在 Web 请求线程中由拦截器填充，请求结束后由 Filter 清理。
 *
 * <p>Service 层可直接调用 {@link #getUserId()} 获取当前登录用户，
 * 无需 Controller 显式传递参数。
 *
 * <p>约定：
 * <ul>
 *   <li>Controller → Service 调用：优先通过 {@code @UserId} 显式传参</li>
 *   <li>Service 深层链路：允许使用本上下文，需在方法注释标注 "依赖 UserContext"</li>
 *   <li>禁止在异步线程（@Async、CompletableFuture）中调用——必须提前 capture userId 传参</li>
 * </ul>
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
