package com.miniim.transport;

import java.util.Map;

/**
 * 传输层会话抽象 — 屏蔽 WebSocket/Netty 底层差异。
 */
public interface Session {

    /** 会话唯一 ID */
    String getSessionId();

    /** 绑定的用户 ID */
    Long getUserId();

    /** 用户是否已鉴权 */
    boolean isAuthenticated();

    /** 标记用户已鉴权 */
    void setAuthenticated(Long userId);

    /** 获取任意属性 */
    Map<String, Object> getAttributes();

    /** 会话是否活跃 */
    boolean isActive();

    /** 关闭会话 */
    void close();
}
