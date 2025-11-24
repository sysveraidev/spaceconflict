package com.spaceconflict.shared.net;

/**
 * Client => Server message requesting to join the session.
 */
public final class JoinRequest implements NetworkMessage {
    private final String playerName;

    public JoinRequest(String playerName) {
        this.playerName = playerName;
    }

    public String getPlayerName() {
        return playerName;
    }

    @Override
    public MessageType getMessageType() {
        return MessageType.JOIN_REQUEST;
    }
}
