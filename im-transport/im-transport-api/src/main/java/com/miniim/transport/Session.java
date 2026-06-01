package com.miniim.transport;

import lombok.Getter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 传输层会话抽象 — 屏蔽 WebSocket/Netty 底层差异。
 *
 * <p>公共字段和通用实现在此收拢，子类只需实现 {@link #isActive()} 和 {@link #close()}。
 */
@Getter
public abstract class Session {

    /** 会话唯一 ID */
    private final String sessionId;

    /** 绑定的用户 ID */
    private Long userId;

    /** 用户是否已鉴权 */
    private boolean authenticated;

    /** 会话临时变量 */
    private final Map<String, Object> attributes = new ConcurrentHashMap<>();

    /** 最近一次心跳时间，初始化为创建时间 */
    private volatile long lastHeartbeat = System.currentTimeMillis();

    protected Session(String sessionId) {
        this.sessionId = sessionId;
    }

    /** 标记用户已鉴权 */
    public void setAuthenticated(Long userId) {
        this.userId = userId;
        this.authenticated = true;
    }

    /** 会话是否活跃 */
    public abstract boolean isActive();

    /** 关闭会话 */
    public abstract void close();

    /** 更新心跳时间 */
    public void setLastHeartbeat(long timestamp) {
        this.lastHeartbeat = timestamp;
    }
}