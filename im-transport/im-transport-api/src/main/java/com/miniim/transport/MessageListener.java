package com.miniim.transport;

/**
 * 消息到达回调 — Transport 层收到字节后回调上层 Gateway。
 */
@FunctionalInterface
public interface MessageListener {

    /**
     * @param session 消息来源会话
     * @param payload 原始字节（由上层 Codec 解码）
     */
    void onMessage(Session session, byte[] payload);
}
