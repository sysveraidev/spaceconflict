package com.spaceconflict.client;

import com.spaceconflict.shared.model.AsteroidState;
import com.spaceconflict.shared.model.GameConfig;
import com.spaceconflict.shared.model.GameState;
import com.spaceconflict.shared.model.PlayerState;
import com.spaceconflict.shared.model.ProjectileState;
import com.spaceconflict.shared.model.Vector2D;
import com.spaceconflict.shared.net.JoinRequest;
import com.spaceconflict.shared.net.StateSnapshot;
import com.spaceconflict.shared.net.InputUpdate;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.HashSet;
import java.util.Set;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputDialog;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.animation.AnimationTimer;
import javafx.scene.media.AudioClip;

/**
 * JavaFX entry point that renders a minimal game screen and keeps the client running.
 */
public final class SpaceConflictFxClient extends Application {

    private static final double CANVAS_WIDTH = 960.0;
    private static final double CANVAS_HEIGHT = 540.0;

    private Canvas canvas;
    private Label statusLabel;
    private FlowPane scorePane;
    private GameClient gameClient;
    private String playerName;
    private UUID playerId;
    private long inputSequence;
    private boolean thrusting;
    private boolean turningLeft;
    private boolean turningRight;
    private boolean firing;
    private AnimationTimer inputSender;
    private long lastInputSentNanos;
    private final Set<UUID> activeExplosionSounds = new HashSet<>();
    private AudioClip explosionSound;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        List<String> args = getParameters().getUnnamed();
        String host = args.size() > 0 ? args.get(0) : "localhost";
        int port = args.size() > 1 ? parsePort(args.get(1)) : 5000;
        playerName = args.size() > 2 ? args.get(2) : "Pilot-" + ThreadLocalRandom.current().nextInt(10_000);

        statusLabel = new Label("Connecting to " + host + ":" + port + "...");
        scorePane = new FlowPane();
        canvas = new Canvas(CANVAS_WIDTH, CANVAS_HEIGHT);

        BorderPane root = new BorderPane(canvas);
        VBox top = new VBox(statusLabel, scorePane);
        root.setTop(top);

        stage.setTitle("Space Conflict");
        stage.setScene(new Scene(root));
        stage.show();

        promptForPlayerName();
        explosionSound = createExplosionSound();

        gameClient = new GameClient();
        gameClient.setSnapshotListener(snapshot -> Platform.runLater(() -> renderSnapshot(snapshot)));
        gameClient.setJoinAcceptedListener(id -> Platform.runLater(() -> handleJoinAccepted(id)));

        gameClient.connectAsync(host, port, success -> {
            if (success) {
                gameClient.send(new JoinRequest(playerName));
                Platform.runLater(() -> statusLabel.setText("Connected as " + playerName));
            } else {
                Platform.runLater(() -> statusLabel.setText("Failed to connect to " + host + ":" + port));
            }
        });

        setupInputHandling(root.getScene());
    }

    @Override
    public void stop() {
        if (inputSender != null) {
            inputSender.stop();
        }
        if (gameClient != null) {
            gameClient.shutdown();
        }
    }

    private int parsePort(String rawPort) {
        try {
            return Integer.parseInt(rawPort);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Port must be an integer: " + rawPort, e);
        }
    }

    private void renderSnapshot(StateSnapshot snapshot) {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        double width = canvas.getWidth();
        double height = canvas.getHeight();

        gc.setFill(Color.web("#050a16"));
        gc.fillRect(0, 0, width, height);

        GameState state = snapshot.getState();
        double scaleX = width / GameConfig.WORLD_WIDTH;
        double scaleY = height / GameConfig.WORLD_HEIGHT;
        double scale = Math.min(scaleX, scaleY);

        gc.setFill(Color.DARKSLATEGRAY);
        state.getAsteroids().forEach(asteroid -> drawCircle(gc, asteroid.getPosition(), asteroid.getRadius(), scaleX, scaleY, scale));

        gc.setFill(Color.ORANGE);
        state.getProjectiles().forEach(projectile -> drawCircle(gc, projectile.getPosition(), projectile.getRadius(), scaleX, scaleY, scale));

        scorePane.getChildren().clear();
        for (PlayerState player : state.getPlayers()) {
            Color color = colorFromRgb(player.getColorRgb());
            if (player.getExplosionTimer() > 0.0) {
                drawExplosion(gc, player.getPosition(), scaleX, scaleY, player.getExplosionTimer(), color);
                if (explosionSound != null && activeExplosionSounds.add(player.getPlayerId())) {
                    explosionSound.play();
                }
            } else {
                drawShip(gc, player.getPosition(), player.getRotationRadians(), scaleX, scaleY, scale, color);
                activeExplosionSounds.remove(player.getPlayerId());
            }
            Label entry = new Label(player.getDisplayName() + "=" + player.getScore());
            entry.setTextFill(color);
            scorePane.getChildren().add(entry);
        }
        statusLabel.setText("Players " + state.getPlayers().size() + " | You: " + playerName);
    }

    private void drawShip(GraphicsContext gc,
                          Vector2D position,
                          double rotation,
                          double scaleX,
                          double scaleY,
                          double scale,
                          Color color) {
        double x = position.getX() * scaleX;
        double y = position.getY() * scaleY;
        double radius = GameConfig.SHIP_RADIUS * scale;

        double angle1 = rotation;
        double angle2 = rotation + Math.toRadians(140);
        double angle3 = rotation - Math.toRadians(140);

        double[] xs = {
                x + Math.cos(angle1) * radius,
                x + Math.cos(angle2) * radius,
                x + Math.cos(angle3) * radius
        };
        double[] ys = {
                y + Math.sin(angle1) * radius,
                y + Math.sin(angle2) * radius,
                y + Math.sin(angle3) * radius
        };
        gc.setFill(color);
        gc.fillPolygon(xs, ys, 3);
    }

    private void drawCircle(GraphicsContext gc,
                            Vector2D position,
                            double radius,
                            double scaleX,
                            double scaleY,
                            double scale) {
        double x = position.getX() * scaleX;
        double y = position.getY() * scaleY;
        double scaledRadius = radius * scale;
        gc.fillOval(x - scaledRadius, y - scaledRadius, scaledRadius * 2, scaledRadius * 2);
    }

    private void drawExplosion(GraphicsContext gc,
                               Vector2D position,
                               double scaleX,
                               double scaleY,
                               double explosionTimer,
                               Color color) {
        double x = position.getX() * scaleX;
        double y = position.getY() * scaleY;
        double progress = Math.max(0.0, Math.min(1.0, (2.0 - explosionTimer) / 2.0));
        double baseRadius = GameConfig.SHIP_RADIUS * Math.max(scaleX, scaleY);
        double radius = baseRadius * (1.0 + progress * 2.0);
        double alpha = 1.0 - progress;
        gc.setFill(new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha));
        gc.fillOval(x - radius, y - radius, radius * 2, radius * 2);
        gc.setStroke(Color.YELLOW);
        gc.setLineWidth(2.0);
        gc.strokeOval(x - radius * 0.5, y - radius * 0.5, radius, radius);
    }

    private void handleJoinAccepted(UUID id) {
        this.playerId = id;
        this.inputSequence = 0L;
        statusLabel.setText("Connected as " + playerName + " (" + id + ")");
        startInputLoop();
    }

    private void setupInputHandling(Scene scene) {
        scene.setOnKeyPressed(event -> {
            KeyCode code = event.getCode();
            switch (code) {
                case UP -> thrusting = true;
                case LEFT -> turningLeft = true;
                case RIGHT -> turningRight = true;
                case SPACE -> firing = true;
                default -> { }
            }
        });
        scene.setOnKeyReleased(event -> {
            KeyCode code = event.getCode();
            switch (code) {
                case UP -> thrusting = false;
                case LEFT -> turningLeft = false;
                case RIGHT -> turningRight = false;
                case SPACE -> firing = false;
                default -> { }
            }
        });
    }

    private void promptForPlayerName() {
        TextInputDialog dialog = new TextInputDialog(playerName);
        dialog.setTitle("Choose Call Sign");
        dialog.setHeaderText("Enter your player name");
        dialog.setContentText("Name:");
        Optional<String> result = dialog.showAndWait();
        result.ifPresent(input -> {
            String trimmed = input.trim();
            if (!trimmed.isEmpty()) {
                playerName = trimmed;
            }
        });
    }

    private void startInputLoop() {
        if (inputSender != null) {
            inputSender.stop();
        }
        inputSender = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (playerId == null) {
                    return;
                }
                double turn = (turningLeft ? -1.0 : 0.0) + (turningRight ? 1.0 : 0.0);
                double thrust = thrusting ? 1.0 : 0.0;
                boolean fire = firing;

                // Limit send rate to ~60 Hz.
                if (now - lastInputSentNanos < 16_000_000L) {
                    return;
                }
                lastInputSentNanos = now;
                inputSequence++;
                gameClient.send(new InputUpdate(playerId, thrust, turn, fire, inputSequence));
            }
        };
        inputSender.start();
    }

    private Color colorFromRgb(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return Color.rgb(r, g, b);
    }

    private AudioClip createExplosionSound() {
        try {
            // Generate a tiny WAV tone and write to temp file.
            byte[] data = generateBeepWav();
            File temp = File.createTempFile("explosion", ".wav");
            temp.deleteOnExit();
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(data);
            }
            return new AudioClip(temp.toURI().toString());
        } catch (IOException e) {
            return null;
        }
    }

    private byte[] generateBeepWav() {
        int sampleRate = 8000;
        double durationSeconds = 0.25;
        int samples = (int) (sampleRate * durationSeconds);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            // WAV header for 8-bit mono PCM
            out.write("RIFF".getBytes());
            writeInt(out, 36 + samples);
            out.write("WAVE".getBytes());
            out.write("fmt ".getBytes());
            writeInt(out, 16); // PCM chunk size
            writeShort(out, (short) 1); // PCM
            writeShort(out, (short) 1); // mono
            writeInt(out, sampleRate);
            writeInt(out, sampleRate); // byte rate
            writeShort(out, (short) 1); // block align
            writeShort(out, (short) 8); // bits per sample
            out.write("data".getBytes());
            writeInt(out, samples);
            // samples
            for (int i = 0; i < samples; i++) {
                double t = i / (double) sampleRate;
                double val = Math.sin(2 * Math.PI * 440 * t) * Math.exp(-8 * t); // decaying beep
                int sample = (int) ((val * 0.4 + 0.5) * 255);
                out.write(sample & 0xFF);
            }
            return out.toByteArray();
        } catch (IOException e) {
            return new byte[0];
        }
    }

    private void writeInt(ByteArrayOutputStream out, int value) throws IOException {
        out.write(value & 0xFF);
        out.write((value >> 8) & 0xFF);
        out.write((value >> 16) & 0xFF);
        out.write((value >> 24) & 0xFF);
    }

    private void writeShort(ByteArrayOutputStream out, short value) throws IOException {
        out.write(value & 0xFF);
        out.write((value >> 8) & 0xFF);
    }
}
