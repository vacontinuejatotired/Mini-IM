package com.miniim.codec;

import com.miniim.protocol.ImMessage;
import com.miniim.transport.Session;

/**
 * 编解码桥接层 — 负责消息对象与传输字节之间的转换。
 * 不同 Protocol + Transport 组合有不同的 Codec 实现。
 */
public interface MessageCodec {

    /**
     * 将消息对象编码为可传输的字节数组。
     * JSON + WebSocket → 文本帧字节
     * Protobuf + Netty → 二进制帧字节
     */
    byte[] encode(Session session, ImMessage message) throws CodecException;

    /**
     * 将接收字节解码为消息对象。
     */
    ImMessage decode(Session session, byte[] payload) throws CodecException;

    /**
     * 编解码异常
     */
    class CodecException extends RuntimeException {
        public CodecException(String message) {
            super(message);
        }

        public CodecException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
