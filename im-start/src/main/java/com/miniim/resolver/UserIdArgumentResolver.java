package com.miniim.resolver;

import com.miniim.common.annotation.UserId;
import com.miniim.common.context.UserContext;
import com.miniim.common.exception.UnauthException;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * 解析 {@link UserId @UserId} 注解的 Controller 参数，从 {@link UserContext} 中注入当前用户 ID。
 *
 * <p>使用方式：
 * <pre>{@code
 * @GetMapping("/foo")
 * public Result<?> foo(@UserId Long userId) { ... }
 * }</pre>
 */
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
