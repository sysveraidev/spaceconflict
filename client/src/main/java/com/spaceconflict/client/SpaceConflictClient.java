package com.spaceconflict.client;

import com.spaceconflict.shared.model.PlayerState;
import com.spaceconflict.shared.net.StateSnapshot;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Logger;

/**
 * Console entry point for manually exercising the {@link GameClient}.
 */
public final class SpaceConflictClient {

    private static final Logger LOGGER = Logger.getLogger(SpaceConflictClient.class.getName());
    private static final DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ISO_INSTANT;

    private SpaceConflictClient() {
    }

    public static void main(String[] args) throws IOException {
        String host = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? parsePort(args[1]) : 5000;

        LOGGER.info(() -> "Starting client targeting " + host + ":" + port);

        GameClient gameClient = new GameClient();
        Runtime.getRuntime().addShutdownHook(new Thread(gameClient::shutdown));
        gameClient.setSnapshotListener(SpaceConflictClient::logSnapshotSummary);

        CompletableFuture<Boolean> connection = new CompletableFuture<>();
        gameClient.connectAsync(host, port, connection::complete);

        boolean connected = awaitConnection(connection);
        if (!connected) {
            LOGGER.severe("Unable to connect to server");
            gameClient.shutdown();
            return;
        }

        LOGGER.info("Connected to server. Press ENTER to disconnect.");
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(System.in))) {
            reader.readLine();
        }

        LOGGER.info("Disconnecting client");
        gameClient.shutdown();
    }

    private static int parsePort(String rawPort) {
        try {
            return Integer.parseInt(rawPort);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Port must be an integer: " + rawPort, e);
        }
    }

    private static boolean awaitConnection(CompletableFuture<Boolean> connection) {
        try {
            return connection.get(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException e) {
            LOGGER.severe("Client connection failed: " + e.getCause());
            return false;
        } catch (TimeoutException e) {
            LOGGER.severe("Timed out waiting for server connection");
            return false;
        }
    }

    private static void logSnapshotSummary(StateSnapshot snapshot) {
        StringBuilder builder = new StringBuilder("Snapshot @ ")
                .append(TIMESTAMP_FORMATTER.format(snapshot.getState().getTimestamp()))
                .append(" tick=").append(snapshot.getTick())
                .append(" players=");

        snapshot.getState().getPlayers()
                .stream()
                .map(SpaceConflictClient::formatPlayer)
                .forEach(player -> builder.append("\n  ").append(player));

        LOGGER.info(builder::toString);
    }

    private static String formatPlayer(PlayerState player) {
        return player.getDisplayName() + " score=" + player.getScore();
    }
}
