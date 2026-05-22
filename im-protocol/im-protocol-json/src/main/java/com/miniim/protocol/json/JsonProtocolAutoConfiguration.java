package com.miniim.protocol.json;

import com.miniim.protocol.MessageProtocol;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "im.protocol.type", havingValue = "json", matchIfMissing = true)
public class JsonProtocolAutoConfiguration {

    @Bean
    public MessageProtocol messageProtocol() {
        return new JsonMessageProtocol();
    }
}
