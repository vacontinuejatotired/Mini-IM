package com.miniim.router;

import com.miniim.protocol.ImMessage;

import java.util.concurrent.CompletableFuture;

/**
 * 消息路由抽象 — 负责将消息路由到目标用户所在的网关节点。
 * 实现类：{@code DirectMessageRouter}、{@code RedisPubSubRouter}、{@code RocketMqRouter}
 */
public interface MessageRouter {

    /** 路由模式 */
    RouteMode getMode();

    /** 发送消息到目标用户 */
    CompletableFuture<RouteResult> route(ImMessage message);

    /** 注册本地消息接收器（MQ 模式下消费消息） */
    void registerReceiver(MessageReceiver receiver);

    /** 路由结果 */
    class RouteResult {
        private final boolean success;
        private final String detail;

        public RouteResult(boolean success, String detail) {
            this.success = success;
            this.detail = detail;
        }

        public static RouteResult ok() {
            return new RouteResult(true, "ok");
        }

        public static RouteResult fail(String reason) {
            return new RouteResult(false, reason);
        }

        public boolean isSuccess() { return success; }
        public String getDetail() { return detail; }
    }
}
