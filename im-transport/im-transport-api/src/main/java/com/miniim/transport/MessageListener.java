package com.miniim.transport;

/**
 * Transport 层回调接口 — 收到消息或会话关闭时回调上层 Gateway。
 */
public interface MessageListener {

    /**
     * @param session 消息来源会话
     * @param payload 原始字节（由上层 Codec 解码）
     */
    void onMessage(Session session, byte[] payload);

    /**
     * 会话关闭回调。<br>
     * Transport 层在确认用户真正离线（非被新会话替换）时调用。
     *
     * @param session 已关闭的会话
     */
    default void onSessionClosed(Session session) {
        // 默认空实现，子类按需覆盖
    }
}
