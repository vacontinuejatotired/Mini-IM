package com.miniim.protocol;

public enum ProtocolType {

    JSON("application/json"),
    PROTOBUF("application/x-protobuf");

    private final String contentType;

    ProtocolType(String contentType) {
        this.contentType = contentType;
    }

    public String getContentType() {
        return contentType;
    }
}
