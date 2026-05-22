package com.miniim.router.direct;

import com.miniim.router.MessageRouter;
import com.miniim.transport.TransportServer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "im.router.type", havingValue = "direct", matchIfMissing = true)
public class DirectRouterAutoConfiguration {

    @Bean
    public MessageRouter messageRouter(TransportServer transportServer) {
        return new DirectMessageRouter(transportServer);
    }
}
