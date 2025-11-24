package com.spaceconflict.server;

import com.spaceconflict.shared.model.GameConfig;
import com.spaceconflict.shared.model.GameState;
import com.spaceconflict.shared.net.Disconnect;
import com.spaceconflict.shared.net.InputUpdate;
import com.spaceconflict.shared.net.JoinAccepted;
import com.spaceconflict.shared.net.JoinRejected;
import com.spaceconflict.shared.net.JoinRequest;
import com.spaceconflict.shared.net.MessageSerializer;
import com.spaceconflict.shared.net.NetworkMessage;
import com.spaceconflict.shared.net.Ping;
import com.spaceconflict.shared.net.Pong;
import com.spaceconflict.shared.net.StateSnapshot;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Non-blocking NIO-based game server implementing the authoritative simulation and networking loop.
 */
public final class GameServer {

    private static final Logger LOGGER = Logger.getLogger(GameServer.class.getName());

    private final ServerConfiguration configuration;
    private final Map<SocketChannel, ClientSession> clients = new HashMap<>();
    private final GameWorld world = new GameWorld();

    private Selector selector;
    private volatile boolean running;

    private long lastTickNanos;
    private double accumulatorSeconds;

    public GameServer(ServerConfiguration configuration) {
        this.configuration = configuration;
    }

    /**
     * Starts the networking layer and enters the accept/select/game-loop cycle.
     */
    public void start() {
        double tickDurationSeconds = 1.0 / configuration.tickRate();
        try (Selector selector = Selector.open();
             ServerSocketChannel serverChannel = ServerSocketChannel.open()) {
            this.selector = selector;
            serverChannel.configureBlocking(false);
            serverChannel.bind(new InetSocketAddress(configuration.port()));
            serverChannel.register(selector, SelectionKey.OP_ACCEPT);

            running = true;
            lastTickNanos = System.nanoTime();
            LOGGER.info(() -> "Server listening on port " + configuration.port());

            while (running) {
                selector.select(5);
                Iterator<SelectionKey> keyIterator = selector.selectedKeys().iterator();
                while (keyIterator.hasNext()) {
                    SelectionKey key = keyIterator.next();
                    keyIterator.remove();
                    if (!key.isValid()) {
                        continue;
                    }
                    if (key.isAcceptable()) {
                        acceptClient(serverChannel, selector);
                    } else {
                        if (key.isReadable()) {
                            readFromClient(key);
                        }
                        if (!key.isValid()) {
                            continue;
                        }
                        if (key.isWritable()) {
                            writeToClient(key);
                        }
                    }
                }

                long now = System.nanoTime();
                accumulatorSeconds += (now - lastTickNanos) / 1_000_000_000.0;
                lastTickNanos = now;

                while (accumulatorSeconds >= tickDurationSeconds) {
                    GameState state = world.update(tickDurationSeconds);
                    broadcastState(state);
                    accumulatorSeconds -= tickDurationSeconds;
                }
            }
        } catch (IOException e) {
            LOGGER.log(Level.SEVERE, "Unhandled exception in server loop", e);
        } finally {
            shutdownConnections();
        }
    }

    /**
     * Signals the server to shutdown gracefully on JVM exit.
     */
    public void shutdownGracefully() {
        running = false;
        if (selector != null) {
            selector.wakeup();
        }
    }

    private void acceptClient(ServerSocketChannel serverChannel, Selector selector) {
        try {
            SocketChannel clientChannel = serverChannel.accept();
            if (clientChannel == null) {
                return;
            }
            clientChannel.configureBlocking(false);
            ClientSession session = new ClientSession(clientChannel);
            SelectionKey key = clientChannel.register(selector, SelectionKey.OP_READ, session);
            session.setSelectionKey(key);
            clients.put(clientChannel, session);
            String remoteAddress = String.valueOf(clientChannel.getRemoteAddress());
            LOGGER.info(() -> "Accepted connection from " + remoteAddress);
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Failed to accept client", e);
        }
    }

    private void readFromClient(SelectionKey key) {
        SocketChannel channel = (SocketChannel) key.channel();
        ClientSession session = (ClientSession) key.attachment();
        if (session == null) {
            session = clients.get(channel);
            if (session == null) {
                return;
            }
        }

        ByteBuffer buffer = session.getReadBuffer();
        try {
            int read = channel.read(buffer);
            if (read == -1) {
                disconnectClient(session, "Remote closed");
                return;
            }
            if (read == 0) {
                return;
            }

            buffer.flip();
            while (buffer.remaining() >= Integer.BYTES) {
                buffer.mark();
                int length = buffer.getInt();
                if (buffer.remaining() < length) {
                    buffer.reset();
                    break;
                }
                byte[] payloadBytes = new byte[length];
                buffer.get(payloadBytes);
                String payload = new String(payloadBytes, StandardCharsets.UTF_8);
                NetworkMessage message = MessageSerializer.deserialize(payload);
                handleMessage(session, message);
            }
            buffer.compact();
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "IO error reading from client", e);
            disconnectClient(session, "IO error");
        }
    }

    private void writeToClient(SelectionKey key) {
        ClientSession session = (ClientSession) key.attachment();
        if (session == null) {
            return;
        }
        SocketChannel channel = session.getChannel();
        try {
            ByteBuffer current = session.peekOutbound();
            while (current != null) {
                channel.write(current);
                if (current.hasRemaining()) {
                    break;
                }
                session.popOutbound();
                current = session.peekOutbound();
            }
            if (!session.hasPendingOutbound()) {
                key.interestOps(key.interestOps() & ~SelectionKey.OP_WRITE);
            }
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "IO error writing to client", e);
            disconnectClient(session, "IO error");
        }
    }

    private void handleMessage(ClientSession session, NetworkMessage message) {
        switch (message.getMessageType()) {
            case JOIN_REQUEST -> handleJoin(session, (JoinRequest) message);
            case INPUT_UPDATE -> handleInput(session, (InputUpdate) message);
            case DISCONNECT -> disconnectClient(session, ((Disconnect) message).getReason());
            case PING -> sendMessage(session, new Pong(((Ping) message).getTimestamp()));
            default -> LOGGER.fine(() -> "Unhandled message type: " + message.getMessageType());
        }
    }

    private void handleJoin(ClientSession session, JoinRequest joinRequest) {
        if (session.getPlayerId() != null) {
            LOGGER.fine("Join request received for already joined session");
            return;
        }
        if (world.getPlayerCount() >= GameConfig.MAX_PLAYERS) {
            sendMessage(session, new JoinRejected("Server full"));
            return;
        }
        UUID playerId = UUID.randomUUID();
        session.setPlayerId(playerId);
        session.setDisplayName(joinRequest.getPlayerName());
        world.addPlayer(playerId, joinRequest.getPlayerName());
        sendMessage(session, new JoinAccepted(playerId));
    }

    private void handleInput(ClientSession session, InputUpdate update) {
        if (session.getPlayerId() == null) {
            return;
        }
        if (!session.getPlayerId().equals(update.getPlayerId())) {
            LOGGER.fine(() -> "Mismatched player id in input update from session");
            return;
        }
        session.setLastProcessedInput(update.getSequenceNumber());
        world.submitInput(update);
    }

    private void broadcastState(GameState state) {
        if (clients.isEmpty()) {
            return;
        }
        for (ClientSession session : clients.values()) {
            if (session.getSelectionKey() == null || !session.getSelectionKey().isValid()) {
                continue;
            }
            long lastProcessed = session.getPlayerId() == null
                    ? -1L
                    : world.getLastProcessedInput(session.getPlayerId());
            StateSnapshot snapshot = new StateSnapshot(state, world.getTick(), lastProcessed);
            sendMessage(session, snapshot);
        }
    }

    private void sendMessage(ClientSession session, NetworkMessage message) {
        session.queueMessage(message);
        SelectionKey key = session.getSelectionKey();
        if (key != null && key.isValid()) {
            key.interestOps(key.interestOps() | SelectionKey.OP_WRITE);
            if (selector != null) {
                selector.wakeup();
            }
        }
    }

    private void disconnectClient(ClientSession session, String reason) {
        SocketChannel channel = session.getChannel();
        LOGGER.info(() -> "Disconnecting client " + channel + " : " + reason);
        clients.remove(channel);
        if (session.getPlayerId() != null) {
            world.removePlayer(session.getPlayerId());
        }
        SelectionKey key = session.getSelectionKey();
        if (key != null) {
            key.cancel();
        }
        try {
            channel.close();
        } catch (IOException e) {
            LOGGER.log(Level.FINE, "Error closing channel", e);
        }
        session.resetState();
    }

    private void shutdownConnections() {
        clients.values().forEach(session -> {
            try {
                session.getChannel().close();
            } catch (IOException e) {
                LOGGER.log(Level.FINER, "Error closing channel during shutdown", e);
            }
        });
        clients.clear();
    }
}
