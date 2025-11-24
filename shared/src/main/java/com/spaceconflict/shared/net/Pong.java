package com.spaceconflict.shared.net;

/**
 * Response to {@link Ping}.
 */
public final class Pong implements NetworkMessage {
    private final long timestamp;

    public Pong(long timestamp) {
        this.timestamp = timestamp;
    }

    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public MessageType getMessageType() {
        return MessageType.PONG;
    }
}
