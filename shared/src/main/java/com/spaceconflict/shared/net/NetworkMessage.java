package com.spaceconflict.shared.net;

import java.io.Serializable;

/**
 * Marker interface for all serialized network messages.
 */
public interface NetworkMessage extends Serializable {
    MessageType getMessageType();
}
