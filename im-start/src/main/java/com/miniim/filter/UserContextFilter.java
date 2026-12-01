package com.miniim.filter;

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
 * 确保每个请求结束后清理 {@link UserContext}，防止 ThreadLocal 内存泄漏。
 *
 * <p>优先级最高（HIGHEST_PRECEDENCE），在请求进入时防御性清空残留上下文，
 * 在请求结束后（finally）确保清理。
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
