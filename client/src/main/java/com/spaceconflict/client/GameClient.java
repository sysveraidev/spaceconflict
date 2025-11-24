package com.spaceconflict.client;

import com.spaceconflict.shared.net.MessageSerializer;
import com.spaceconflict.shared.net.NetworkMessage;
import com.spaceconflict.shared.net.StateSnapshot;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.AsynchronousSocketChannel;
import java.nio.channels.CompletionHandler;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Lightweight asynchronous networking client for the Space Conflict game.
 */
public final class GameClient {

    private static final Logger LOGGER = Logger.getLogger(GameClient.class.getName());

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "game-client-network");
        thread.setDaemon(true);
        return thread;
    });

    private AsynchronousSocketChannel channel;
    private volatile boolean shuttingDown;
    private volatile Consumer<StateSnapshot> snapshotListener;
    private volatile Consumer<java.util.UUID> joinAcceptedListener;

    public void connectAsync(String host, int port, Consumer<Boolean> onComplete) {
        Objects.requireNonNull(onComplete, "onComplete");
        executor.submit(() -> {
            try {
                channel = AsynchronousSocketChannel.open();
                channel.connect(new InetSocketAddress(host, port), null,
                        new CompletionHandler<>() {
                            @Override
                            public void completed(Void result, Object attachment) {
                                LOGGER.info("Connected to server");
                                onComplete.accept(true);
                                beginRead();
                            }

                            @Override
                            public void failed(Throwable exc, Object attachment) {
                                LOGGER.log(Level.WARNING, "Failed to connect", exc);
                                onComplete.accept(false);
                            }
                        });
            } catch (IOException e) {
                LOGGER.log(Level.SEVERE, "Error opening connection", e);
                onComplete.accept(false);
            }
        });
    }

    public void setSnapshotListener(Consumer<StateSnapshot> snapshotListener) {
        this.snapshotListener = snapshotListener;
    }

    public void setJoinAcceptedListener(Consumer<java.util.UUID> joinAcceptedListener) {
        this.joinAcceptedListener = joinAcceptedListener;
    }

    public void send(NetworkMessage message) {
        if (channel == null || !channel.isOpen()) {
            return;
        }
        String payload = MessageSerializer.serialize(message);
        byte[] data = payload.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(Integer.BYTES + data.length);
        buffer.putInt(data.length);
        buffer.put(data);
        buffer.flip();
        channel.write(buffer, null, new CompletionHandler<>() {
            @Override
            public void completed(Integer result, Object attachment) {
                // No-op for now.
            }

            @Override
            public void failed(Throwable exc, Object attachment) {
                LOGGER.log(Level.WARNING, "Failed to send message", exc);
            }
        });
    }

    public void shutdown() {
        shuttingDown = true;
        snapshotListener = null;
        executor.shutdownNow();
        if (channel != null) {
            try {
                channel.close();
            } catch (IOException e) {
                LOGGER.log(Level.FINE, "Error closing channel", e);
            }
        }
    }

    private void beginRead() {
        ByteBuffer lengthBuffer = ByteBuffer.allocate(Integer.BYTES);
        channel.read(lengthBuffer, null, new CompletionHandler<>() {
            @Override
            public void completed(Integer result, Object attachment) {
                if (result == -1) {
                    LOGGER.info("Server closed connection");
                    shutdown();
                    return;
                }
                if (lengthBuffer.hasRemaining()) {
                    channel.read(lengthBuffer, null, this);
                    return;
                }
                lengthBuffer.flip();
                int length = lengthBuffer.getInt();
                ByteBuffer payloadBuffer = ByteBuffer.allocate(length);
                channel.read(payloadBuffer, null, new CompletionHandler<>() {
                    @Override
                    public void completed(Integer result, Object attachment) {
                        if (result == -1) {
                            LOGGER.info("Server closed connection");
                            shutdown();
                            return;
                        }
                        if (payloadBuffer.hasRemaining()) {
                            channel.read(payloadBuffer, null, this);
                            return;
                        }
                        payloadBuffer.flip();
                        byte[] payloadBytes = new byte[payloadBuffer.remaining()];
                        payloadBuffer.get(payloadBytes);
                        String payload = new String(payloadBytes, StandardCharsets.UTF_8);
                        NetworkMessage message = MessageSerializer.deserialize(payload);
                        LOGGER.fine(() -> "Received message " + message.getMessageType());
                        handleMessage(message);
                        beginRead(); // Continue reading next message.
                    }

                    @Override
                    public void failed(Throwable exc, Object attachment) {
                        if (handleReadFailure(exc)) {
                            return;
                        }
                        LOGGER.log(Level.WARNING, "Failed to read payload", exc);
                        shutdown();
                    }
                });
            }

            @Override
            public void failed(Throwable exc, Object attachment) {
                if (handleReadFailure(exc)) {
                    return;
                }
                LOGGER.log(Level.WARNING, "Failed to read message length", exc);
                shutdown();
            }
        });
    }

    private boolean handleReadFailure(Throwable exc) {
        if (shuttingDown && exc instanceof AsynchronousCloseException) {
            LOGGER.fine("Read aborted during shutdown");
            return true;
        }
        return false;
    }

    private void handleMessage(NetworkMessage message) {
        switch (message.getMessageType()) {
            case STATE_SNAPSHOT -> {
                Consumer<StateSnapshot> listener = snapshotListener;
                if (listener != null) {
                    listener.accept((StateSnapshot) message);
                }
            }
            case JOIN_ACCEPTED -> {
                Consumer<java.util.UUID> listener = joinAcceptedListener;
                if (listener != null) {
                    listener.accept(((com.spaceconflict.shared.net.JoinAccepted) message).getPlayerId());
                }
            }
            default -> LOGGER.fine(() -> "Unhandled message type: " + message.getMessageType());
        }
    }
}
