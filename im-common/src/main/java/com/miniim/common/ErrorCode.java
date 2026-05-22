package com.miniim.common;

import lombok.Getter;

@Getter
public enum ErrorCode {

    // System errors
    SYSTEM_ERROR(1000, "系统错误"),
    PARAM_INVALID(1001, "参数无效"),

    // User errors
    USER_NOT_FOUND(2001, "用户不存在"),
    USER_PASSWORD_ERROR(2002, "密码错误"),
    USER_TOKEN_EXPIRED(2003, "Token 已过期"),
    USER_TOKEN_INVALID(2004, "Token 无效"),
    USER_NOT_LOGIN(2005, "用户未登录"),

    // Message errors
    MSG_DUPLICATE(3001, "消息重复"),
    MSG_SEND_FAILED(3002, "消息发送失败"),
    MSG_SESSION_NOT_EXIST(3003, "会话不存在"),

    // Connection errors
    CONN_AUTH_FAILED(4001, "连接鉴权失败"),
    CONN_SESSION_CLOSED(4002, "连接已关闭");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
