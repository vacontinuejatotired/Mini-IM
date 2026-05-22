package com.miniim.router.direct;

import com.miniim.router.MessageRouter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "im.router.type", havingValue = "direct", matchIfMissing = true)
public class DirectRouterAutoConfiguration {

    @Bean
    public MessageRouter messageRouter() {
        return new DirectMessageRouter();
    }
}
