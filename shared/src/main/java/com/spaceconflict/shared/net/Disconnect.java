package com.spaceconflict.shared.net;

import java.util.UUID;

/**
 * Notification that a player is disconnecting from the session.
 */
public final class Disconnect implements NetworkMessage {
    private final UUID playerId;
    private final String reason;

    public Disconnect(UUID playerId, String reason) {
        this.playerId = playerId;
        this.reason = reason;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public String getReason() {
        return reason;
    }

    @Override
    public MessageType getMessageType() {
        return MessageType.DISCONNECT;
    }
}
