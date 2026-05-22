package com.miniim.router.direct;

import com.miniim.protocol.ImMessage;
import com.miniim.router.MessageReceiver;
import com.miniim.router.MessageRouter;
import com.miniim.router.RouteMode;
import com.miniim.transport.TransportServer;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.CompletableFuture;

/**
 * 单机直连路由器 — 直接通过本地 Transport 推送到目标用户。
 * 仅适用于单机部署场景。
 */
@Slf4j
public class DirectMessageRouter implements MessageRouter {

    private final TransportServer transportServer;
    private MessageReceiver receiver;

    public DirectMessageRouter(TransportServer transportServer) {
        this.transportServer = transportServer;
    }

    @Override
    public RouteMode getMode() {
        return RouteMode.DIRECT;
    }

    @Override
    public CompletableFuture<RouteResult> route(ImMessage message) {
        // 先回调本地接收器（触发消息落库等）
        if (receiver != null) {
            receiver.onReceive(message);
        }

        // 尝试直接推送给目标用户
        return transportServer.sendToUser(message.getToUid(), new byte[0])
                .thenApply(v -> {
                    log.debug("Direct routed msg {} to user {}", message.getMsgId(), message.getToUid());
                    return RouteResult.ok();
                })
                .exceptionally(e -> {
                    // 目标不在线，消息已落库，等待离线补发
                    log.debug("Target user {} offline, msg {} stored for later", message.getToUid(), message.getMsgId());
                    return RouteResult.ok(); // 不算失败，消息已持久化
                });
    }

    @Override
    public void registerReceiver(MessageReceiver receiver) {
        this.receiver = receiver;
    }
}
