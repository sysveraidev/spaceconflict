package com.spaceconflict.shared.net;

/**
 * Bi-directional keepalive message.
 */
public final class Ping implements NetworkMessage {
    private final long timestamp;

    public Ping(long timestamp) {
        this.timestamp = timestamp;
    }

    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public MessageType getMessageType() {
        return MessageType.PING;
    }
}
