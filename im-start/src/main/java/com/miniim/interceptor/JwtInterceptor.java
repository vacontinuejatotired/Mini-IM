package com.miniim.interceptor;

import com.miniim.common.context.UserContext;
import com.miniim.common.exception.UnauthException;
import com.miniim.user.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class JwtInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String token = extractToken(request);
        if (token == null || !jwtUtil.validateToken(token)) {
            throw new UnauthException();
        }

        Long userId = jwtUtil.getUserIdFromToken(token);
        if (userId == null) {
            throw new UnauthException();
        }
        UserContext.setUserId(userId);
        return true;
    }

    /**
     * 从请求头中提取 JWT 令牌
     */
    private String extractToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        return null;
    }
}