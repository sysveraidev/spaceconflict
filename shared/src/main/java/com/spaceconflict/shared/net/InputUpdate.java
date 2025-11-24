package com.spaceconflict.shared.net;

import java.util.UUID;

/**
 * Client => Server message containing the player's latest input sample.
 */
public final class InputUpdate implements NetworkMessage {
    private final UUID playerId;
    private final double thrust;
    private final double turn;
    private final boolean firing;
    private final long sequenceNumber;

    public InputUpdate(UUID playerId,
                       double thrust,
                       double turn,
                       boolean firing,
                       long sequenceNumber) {
        this.playerId = playerId;
        this.thrust = thrust;
        this.turn = turn;
        this.firing = firing;
        this.sequenceNumber = sequenceNumber;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public double getThrust() {
        return thrust;
    }

    public double getTurn() {
        return turn;
    }

    public boolean isFiring() {
        return firing;
    }

    public long getSequenceNumber() {
        return sequenceNumber;
    }

    @Override
    public MessageType getMessageType() {
        return MessageType.INPUT_UPDATE;
    }
}
