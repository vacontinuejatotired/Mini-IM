package com.miniim.registry.redis;

import com.miniim.registry.ServiceRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.RedisTemplate;

@Configuration
@ConditionalOnProperty(name = "im.registry.type", havingValue = "redis", matchIfMissing = true)
public class RedisRegistryAutoConfiguration {

    @Bean
    public ServiceRegistry serviceRegistry(RedisTemplate<String, Object> redisTemplate) {
        return new RedisServiceRegistry(redisTemplate);
    }
}
