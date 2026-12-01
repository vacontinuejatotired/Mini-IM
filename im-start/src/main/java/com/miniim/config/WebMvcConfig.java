package com.miniim.config;

import com.miniim.interceptor.JwtInterceptor;
import com.miniim.resolver.UserIdArgumentResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/api/**")                // 拦截所有 /api/ 请求
                .excludePathPatterns(                       // 放行以下路径
                        "/api/user/register",
                        "/api/user/login",
                        "/api/trace/**"
                )
                ;
        // WebSocket /ws 不走 Spring MVC，由 WebSocketConfig 单独处理，不需要放行
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new UserIdArgumentResolver());
    }
}