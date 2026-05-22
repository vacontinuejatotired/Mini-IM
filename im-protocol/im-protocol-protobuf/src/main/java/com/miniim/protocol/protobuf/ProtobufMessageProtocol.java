package com.miniim.protocol.protobuf;

import com.miniim.protocol.ImMessage;
import com.miniim.protocol.MessageProtocol;
import com.miniim.protocol.MessageType;
import com.miniim.protocol.ProtocolType;

/**
 * Protobuf 协议实现（骨架）。
 * 实际使用时需编译 .proto 文件生成 ChatMessage 类，替换此处的模拟实现。
 */
public class ProtobufMessageProtocol implements MessageProtocol {

    @Override
    public ProtocolType getType() {
        return ProtocolType.PROTOBUF;
    }

    @Override
    public byte[] serialize(ImMessage message) throws ProtocolException {
        // TODO: 使用 protobuf 生成的 ChatMessage 类
        // ChatMessage proto = ChatMessage.newBuilder()
        //     .setMsgId(message.getMsgId())
        //     .setFromUid(message.getFromUid())
        //     ...
        //     .build();
        // return proto.toByteArray();
        throw new ProtocolException("Protobuf protocol not yet implemented — compile .proto first");
    }

    @Override
    public ImMessage deserialize(byte[] data) throws ProtocolException {
        // TODO: ChatMessage.parseFrom(data)
        throw new ProtocolException("Protobuf protocol not yet implemented — compile .proto first");
    }

    @Override
    public String contentType() {
        return ProtocolType.PROTOBUF.getContentType();
    }
}
