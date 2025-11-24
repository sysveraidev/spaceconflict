package com.spaceconflict.shared.net;

/**
 * Enumerates message types exchanged between clients and the server.
 */
public enum MessageType {
    JOIN_REQUEST,
    JOIN_ACCEPTED,
    JOIN_REJECTED,
    INPUT_UPDATE,
    STATE_SNAPSHOT,
    PING,
    PONG,
    DISCONNECT
}
