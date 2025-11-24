package com.spaceconflict.shared.net;
import java.util.UUID;

/**
 * Server => Client message confirming the join with assigned player id.
 */
public final class JoinAccepted implements NetworkMessage {
    private final UUID playerId;

    public JoinAccepted(UUID playerId) {
        this.playerId = playerId;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    @Override
    public MessageType getMessageType() {
        return MessageType.JOIN_ACCEPTED;
    }
}
