package com.spaceconflict.shared.net;

/**
 * Server => Client message giving a reason for a rejected join attempt.
 */
public final class JoinRejected implements NetworkMessage {
    private final String reason;

    public JoinRejected(String reason) {
        this.reason = reason;
    }

    public String getReason() {
        return reason;
    }

    @Override
    public MessageType getMessageType() {
        return MessageType.JOIN_REJECTED;
    }
}
