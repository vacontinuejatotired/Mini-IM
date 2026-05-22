package com.miniim.router.direct;

import com.miniim.protocol.ImMessage;
import com.miniim.router.MessageReceiver;
import com.miniim.router.MessageRouter;
import com.miniim.router.RouteMode;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.CompletableFuture;

/**
 * 单机直连路由器 — 回调 Gateway（编码+推送由 Gateway 完成）。
 * 仅适用于单机部署场景。
 */
@Slf4j
public class DirectMessageRouter implements MessageRouter {

    private MessageReceiver receiver;

    @Override
    public RouteMode getMode() {
        return RouteMode.DIRECT;
    }

    @Override
    public CompletableFuture<RouteResult> route(ImMessage message) {
        // 回调 ImGatewayServer.onRoutedMessage → 编码后通过 Transport 推送给目标用户
        if (receiver != null) {
            receiver.onReceive(message);
            return CompletableFuture.completedFuture(RouteResult.ok());
        }
        return CompletableFuture.completedFuture(RouteResult.fail("No receiver registered"));
    }

    @Override
    public void registerReceiver(MessageReceiver receiver) {
        this.receiver = receiver;
    }
}
