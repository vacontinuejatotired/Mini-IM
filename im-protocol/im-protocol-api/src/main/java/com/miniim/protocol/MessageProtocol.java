package com.miniim.protocol;

import com.miniim.common.BizException;

/**
 * 消息协议抽象 — 定义序列化/反序列化规范。
 * 实现类：{@code JsonMessageProtocol}、{@code ProtobufMessageProtocol}
 */
public interface MessageProtocol {

    /** 协议类型 */
    ProtocolType getType();

    /** 将消息对象序列化为字节数组 */
    byte[] serialize(ImMessage message) throws ProtocolException;

    /** 将字节数组反序列化为消息对象 */
    ImMessage deserialize(byte[] data) throws ProtocolException;

    /** MIME 类型标识 */
    String contentType();

    /**
     * 协议层异常
     */
    class ProtocolException extends BizException {
        public ProtocolException(String message) {
            super(message);
        }

        public ProtocolException(String message, Throwable cause) {
            super(-1, message);
            initCause(cause);
        }
    }
}
