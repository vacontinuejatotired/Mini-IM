package com.miniim.codec.core;

import com.miniim.codec.MessageCodec;
import com.miniim.protocol.MessageProtocol;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@AutoConfigureAfter(name = {
    "com.miniim.protocol.json.JsonProtocolAutoConfiguration",
    "com.miniim.protocol.protobuf.ProtobufProtocolAutoConfiguration"
})
public class CodecAutoConfiguration {

    @Bean
    public MessageCodec messageCodec(MessageProtocol protocol) {
        return new DefaultMessageCodec(protocol);
    }
}
