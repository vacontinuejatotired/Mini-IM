package com.miniim.router;

public enum RouteMode {
    /** 单机直连（开发环境） */
    DIRECT,
    /** Redis 发布订阅（小规模分布式） */
    REDIS_PUBSUB,
    /** RocketMQ（生产推荐） */
    ROCKETMQ
}
