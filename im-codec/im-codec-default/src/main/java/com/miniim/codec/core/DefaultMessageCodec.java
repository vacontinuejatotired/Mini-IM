package com.miniim.codec.core;

import com.miniim.codec.MessageCodec;
import com.miniim.protocol.ImMessage;
import com.miniim.protocol.MessageProtocol;
import com.miniim.protocol.ProtocolType;
import com.miniim.transport.Session;

public class DefaultMessageCodec implements MessageCodec {

    private final MessageProtocol protocol;
    private final ProtocolType protocolType;

    public DefaultMessageCodec(MessageProtocol protocol) {
        this.protocol = protocol;
        this.protocolType = protocol.getType();
    }

    @Override
    public byte[] encode(Session session, ImMessage message) throws CodecException {
        try {
            return protocol.serialize(message);
        } catch (Exception e) {
            throw new CodecException("Encode failed with " + protocolType, e);
        }
    }

    @Override
    public ImMessage decode(Session session, byte[] payload) throws CodecException {
        try {
            return protocol.deserialize(payload);
        } catch (Exception e) {
            throw new CodecException("Decode failed with " + protocolType, e);
        }
    }
}
