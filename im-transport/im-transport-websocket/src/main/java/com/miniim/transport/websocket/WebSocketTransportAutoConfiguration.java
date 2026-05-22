package com.miniim.transport.websocket;

import com.miniim.transport.TransportServer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "im.transport.type", havingValue = "websocket", matchIfMissing = true)
public class WebSocketTransportAutoConfiguration {

    @Bean
    public TransportServer transportServer() {
        return new WebSocketTransportServer();
    }
}
