package com.miniim.transport.netty;

import com.miniim.transport.Session;
import io.netty.channel.Channel;
import lombok.Getter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class NettySession implements Session {

    @Getter
    private final String sessionId;

    @Getter
    private Long userId;

    @Getter
    private boolean authenticated;

    private final Channel channel;
    private final Map<String, Object> attributes = new ConcurrentHashMap<>();

    public NettySession(String sessionId, Channel channel) {
        this.sessionId = sessionId;
        this.channel = channel;
    }

    public Channel getChannel() {
        return channel;
    }

    @Override
    public void setAuthenticated(Long userId) {
        this.userId = userId;
        this.authenticated = true;
    }

    @Override
    public Map<String, Object> getAttributes() {
        return attributes;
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
