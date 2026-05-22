package com.miniim.router;

import com.miniim.protocol.ImMessage;

/**
 * 消息接收回调 — Router 收到路由消息后回调，由 Gateway 注册。
 */
@FunctionalInterface
public interface MessageReceiver {

    void onReceive(ImMessage message);
}
