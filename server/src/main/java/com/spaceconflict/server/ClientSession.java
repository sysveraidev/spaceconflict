package com.spaceconflict.server;

import com.spaceconflict.shared.net.NetworkMessage;
import com.spaceconflict.shared.net.MessageSerializer;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Objects;
import java.util.Queue;
import java.util.UUID;

/**
 * Represents a connected client on the server.
 */
final class ClientSession {
    private static final int INITIAL_BUFFER_SIZE = 16 * 1024;

    private final SocketChannel channel;
    private final ByteBuffer readBuffer = ByteBuffer.allocate(INITIAL_BUFFER_SIZE);
    private final Queue<ByteBuffer> outbound = new ArrayDeque<>();

    private SelectionKey selectionKey;
    private UUID playerId;
    private String displayName;
    private long lastProcessedInput = -1L;

    ClientSession(SocketChannel channel) {
        this.channel = channel;
    }

    SocketChannel getChannel() {
        return channel;
    }

    ByteBuffer getReadBuffer() {
        return readBuffer;
    }

    void setSelectionKey(SelectionKey selectionKey) {
        this.selectionKey = selectionKey;
    }

    SelectionKey getSelectionKey() {
        return selectionKey;
    }

    UUID getPlayerId() {
        return playerId;
    }

    void setPlayerId(UUID playerId) {
        this.playerId = playerId;
    }

    String getDisplayName() {
        return displayName;
    }

    void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    long getLastProcessedInput() {
        return lastProcessedInput;
    }

    void setLastProcessedInput(long lastProcessedInput) {
        this.lastProcessedInput = lastProcessedInput;
    }

    void queueMessage(NetworkMessage message) {
        Objects.requireNonNull(message, "message");
        String payload = MessageSerializer.serialize(message);
        byte[] encoded = payload.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(Integer.BYTES + encoded.length);
        buffer.putInt(encoded.length);
        buffer.put(encoded);
        buffer.flip();
        outbound.add(buffer);
    }

    ByteBuffer peekOutbound() {
        return outbound.peek();
    }

    void popOutbound() {
        outbound.poll();
    }

    boolean hasPendingOutbound() {
        return !outbound.isEmpty();
    }

    void resetState() {
        playerId = null;
        displayName = null;
        lastProcessedInput = -1L;
        outbound.clear();
        readBuffer.clear();
    }
}
