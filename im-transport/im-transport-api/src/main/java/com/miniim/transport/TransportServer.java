package com.miniim.transport;

import com.miniim.common.BizException;

import java.util.Collection;
import java.util.concurrent.CompletableFuture;

/**
 * 传输层服务抽象 — 管理连接生命周期和消息推送。
 * 实现类：{@code WebSocketTransportServer}、{@code NettyTransportServer}
 */
public interface TransportServer {

    /** 传输类型 */
    TransportType getType();

    /** 启动服务 */
    void start() throws TransportException;

    /** 优雅关闭 */
    void shutdown() throws TransportException;

    /** 设置消息到达回调 */
    void setMessageListener(MessageListener listener);

    /** 向指定会话推送消息 */
    CompletableFuture<Void> sendTo(String sessionId, byte[] payload);

    /** 向指定用户的所有会话推送消息 */
    CompletableFuture<Void> sendToUser(Long userId, byte[] payload);

    /** 获取所有活跃会话 */
    Collection<Session> getActiveSessions();

    /** 根据 sessionId 获取会话 */
    Session getSession(String sessionId);

    /** 绑定用户与会话（鉴权成功后调用） */
    void bindUser(Long userId, String sessionId);

    /** 解绑用户（会话关闭时调用） */
    void unbindUser(Long userId);

    /** 是否运行中 */
    boolean isRunning();

    /**
     * 传输层异常
     */
    class TransportException extends BizException {
        public TransportException(String message) {
            super(message);
        }

        public TransportException(String message, Throwable cause) {
            super(-1, message);
            initCause(cause);
        }
    }
}
