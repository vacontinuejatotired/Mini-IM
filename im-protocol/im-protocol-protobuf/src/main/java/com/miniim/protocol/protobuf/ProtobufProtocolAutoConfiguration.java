package com.miniim.protocol.protobuf;

import com.miniim.protocol.MessageProtocol;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "im.protocol.type", havingValue = "protobuf")
public class ProtobufProtocolAutoConfiguration {

    @Bean
    public MessageProtocol messageProtocol() {
        return new ProtobufMessageProtocol();
    }
}
