package com.spaceconflict.shared.net;

import com.spaceconflict.shared.model.GameState;

/**
 * Server => Client message broadcasting the authoritative game state.
 */
public final class StateSnapshot implements NetworkMessage {
    private final GameState state;
    private final long tick;
    private final long lastProcessedInput;

    public StateSnapshot(GameState state, long tick, long lastProcessedInput) {
        this.state = state;
        this.tick = tick;
        this.lastProcessedInput = lastProcessedInput;
    }

    public GameState getState() {
        return state;
    }

    public long getTick() {
        return tick;
    }

    public long getLastProcessedInput() {
        return lastProcessedInput;
    }

    @Override
    public MessageType getMessageType() {
        return MessageType.STATE_SNAPSHOT;
    }
}
