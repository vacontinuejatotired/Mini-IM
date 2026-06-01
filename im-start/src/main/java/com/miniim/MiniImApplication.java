package com.miniim;

import com.miniim.codec.core.CodecAutoConfiguration;
import com.miniim.protocol.json.JsonProtocolAutoConfiguration;
import com.miniim.registry.redis.RedisRegistryAutoConfiguration;
import com.miniim.router.direct.DirectRouterAutoConfiguration;
import com.miniim.transport.websocket.WebSocketTransportAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.miniim")
@EnableScheduling
@EnableAsync
@Import({
        // 协议：JSON（可通过 im.protocol.type=protobuf 切换为 ProtobufProtocolAutoConfiguration）
        JsonProtocolAutoConfiguration.class,
        // 传输：WebSocket（可通过 im.transport.type=netty 切换为 NettyTransportAutoConfiguration）
        WebSocketTransportAutoConfiguration.class,
        // 编解码：自动适配当前协议
        CodecAutoConfiguration.class,
        // 路由：单机直连
        DirectRouterAutoConfiguration.class,
        // 注册中心：Redis
        RedisRegistryAutoConfiguration.class,
})
public class MiniImApplication {

    public static void main(String[] args) {
        SpringApplication.run(MiniImApplication.class, args);
    }
}
