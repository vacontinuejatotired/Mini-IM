package com.miniim.transport.netty;

import com.miniim.transport.Session;
import io.netty.channel.Channel;

/**
 * Netty 传输层会话实现。
 */
public class NettySession extends Session {

    private final Channel channel;

    public NettySession(String sessionId, Channel channel) {
        super(sessionId);
        this.channel = channel;
    }

    public Channel getChannel() {
        return channel;
    }

    @Override
    public boolean isActive() {
        return channel.isActive();
    }

    @Override
    public void close() {
        channel.close();
    }
}