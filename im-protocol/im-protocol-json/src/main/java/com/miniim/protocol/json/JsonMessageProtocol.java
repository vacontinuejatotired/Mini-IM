package com.miniim.protocol.json;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniim.protocol.ImMessage;
import com.miniim.protocol.MessageProtocol;
import com.miniim.protocol.ProtocolType;

import java.nio.charset.StandardCharsets;

public class JsonMessageProtocol implements MessageProtocol {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public ProtocolType getType() {
        return ProtocolType.JSON;
    }

    @Override
    public byte[] serialize(ImMessage message) throws ProtocolException {
        try {
            String json = objectMapper.writeValueAsString(message);
            return json.getBytes(StandardCharsets.UTF_8);
        } catch (JsonProcessingException e) {
            throw new ProtocolException("JSON serialize failed", e);
        }
    }

    @Override
    public ImMessage deserialize(byte[] data) throws ProtocolException {
        try {
            return objectMapper.readValue(data, ImMessage.class);
        } catch (Exception e) {
            throw new ProtocolException("JSON deserialize failed", e);
        }
    }

    @Override
    public String contentType() {
        return ProtocolType.JSON.getContentType();
    }
}
