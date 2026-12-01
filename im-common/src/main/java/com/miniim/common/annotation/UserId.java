package com.miniim.common.annotation;

import java.lang.annotation.*;

/**
 * 标注在 Controller 方法参数上，由 {@code UserIdArgumentResolver} 自动注入当前登录用户 ID。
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
public @interface UserId {
}
