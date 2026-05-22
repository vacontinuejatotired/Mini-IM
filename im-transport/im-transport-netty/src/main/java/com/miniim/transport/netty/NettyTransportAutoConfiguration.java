package com.miniim.transport.netty;

import com.miniim.transport.TransportServer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "im.transport.type", havingValue = "netty")
public class NettyTransportAutoConfiguration {

    @Bean
    public TransportServer transportServer() {
        return new NettyTransportServer();
    }
}
