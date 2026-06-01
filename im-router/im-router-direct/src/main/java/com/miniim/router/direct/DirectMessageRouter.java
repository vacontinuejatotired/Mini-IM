package com.miniim.router.direct;

import com.miniim.common.trace.MessageTracer;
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
    private final MessageTracer messageTracer;

    public DirectMessageRouter(MessageTracer messageTracer) {
        this.messageTracer = messageTracer;
    }

    @Override
    public RouteMode getMode() {
        return RouteMode.DIRECT;
    }

    @Override
    public CompletableFuture<RouteResult> route(ImMessage message) {
        log.info("[TRACE] DirectMessageRouter.route: 当前位置=DirectMessageRouter, msgId={}, toUid={}, 接下来=receiver.onReceive() → ImGatewayServer.onRoutedMessage()",
                message.getMsgId(), message.getToUid());
        // 回调 ImGatewayServer.onRoutedMessage → 编码后通过 Transport 推送给目标用户
        if (receiver != null) {
            messageTracer.record(message.getMsgId(), "ROUTED", "DirectMessageRouter",
                    "toUid=" + message.getToUid());
            receiver.onReceive(message);
            log.info("[TRACE] DirectMessageRouter.route: 当前位置=DirectMessageRouter, msgId={}, receiver.onReceive()调用完成, 接收方={} 已进入ImGatewayServer.onRoutedMessage",
                    message.getMsgId(), message.getToUid());
            return CompletableFuture.completedFuture(RouteResult.ok());
        }
        messageTracer.record(message.getMsgId(), "FAILED", "DirectMessageRouter",
                "no receiver registered");
        log.warn("[TRACE] DirectMessageRouter.route: 当前位置=DirectMessageRouter, msgId={}, 没有注册receiver, 路由终止", message.getMsgId());
        return CompletableFuture.completedFuture(RouteResult.fail("No receiver registered"));
    }

    @Override
    public void registerReceiver(MessageReceiver receiver) {
        this.receiver = receiver;
    }
}
