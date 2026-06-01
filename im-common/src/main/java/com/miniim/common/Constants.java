package com.miniim.common;

public final class Constants {

    private Constants() {}

    /** JWT token 在 Header 中的 key */
    public static final String TOKEN_HEADER = "Authorization";

    /** JWT token 前缀 */
    public static final String TOKEN_PREFIX = "Bearer ";

    /** WebSocket 连接路径 */
    public static final String WS_PATH = "/ws";

    /** 心跳间隔（秒） */
    public static final int HEARTBEAT_INTERVAL = 30;

    /** 心跳超时（秒） */
    public static final int HEARTBEAT_TIMEOUT = 90;

    /** 消息重试最大次数 */
    public static final int MAX_RETRY_COUNT = 3;

    /** 离线消息单次拉取上限 */
    public static final int OFFLINE_MSG_BATCH_SIZE = 100;

    /** Redis Key 前缀 */
    public static final String REDIS_PREFIX_ONLINE = "online:";
    public static final String REDIS_PREFIX_UNREAD = "im:unread:";
    public static final String REDIS_PREFIX_SEQ = "seq:";
    public static final String REDIS_PREFIX_NODE = "node:";

    /** 会话 key 分隔符 */
    public static final String SESSION_KEY_SEPARATOR = "_";
}
