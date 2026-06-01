package com.miniim.router.direct;

import com.miniim.common.trace.MessageTracer;
import com.miniim.router.MessageRouter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(name = "im.router.type", havingValue = "direct", matchIfMissing = true)
public class DirectRouterAutoConfiguration {

    private final MessageTracer messageTracer;

    @Bean
    public MessageRouter messageRouter() {
        return new DirectMessageRouter(messageTracer);
    }
}
