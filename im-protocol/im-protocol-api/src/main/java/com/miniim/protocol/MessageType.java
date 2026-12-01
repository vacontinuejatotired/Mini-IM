package com.miniim.protocol;

public enum MessageType {

    /** 鉴权 */
    AUTH,

    /** 聊天消息 */
    CHAT,

    /** ACK 确认 */
    ACK,

    /** 心跳 ping */
    PING,

    /** 心跳 pong */
    PONG,

    /** 拉取离线消息 */
    PULL,

    /** 系统通知 */
    SYSTEM,

    /** 已读回执 */
    READ
}
