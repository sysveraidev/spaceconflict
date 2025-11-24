package com.spaceconflict.shared.model;

import java.io.Serializable;
import java.util.UUID;

/**
 * Snapshot of a player's ship state.
 */
public final class PlayerState implements Serializable {
    private static final long serialVersionUID = 1L;
    private final UUID playerId;
    private final String displayName;
    private final Vector2D position;
    private final Vector2D velocity;
    private final double rotationRadians;
    private final boolean firing;
    private final int score;
    private final int colorRgb;
    private final double explosionTimer;

    public PlayerState(UUID playerId,
                       String displayName,
                       Vector2D position,
                       Vector2D velocity,
                       double rotationRadians,
                       boolean firing,
                       Integer score,
                       int colorRgb,
                       double explosionTimer) {
        this.playerId = playerId;
        this.displayName = displayName;
        this.position = position;
        this.velocity = velocity;
        this.rotationRadians = rotationRadians;
        this.firing = firing;
        this.score = score == null ? 0 : score;
        this.colorRgb = colorRgb;
        this.explosionTimer = explosionTimer;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Vector2D getPosition() {
        return position;
    }

    public Vector2D getVelocity() {
        return velocity;
    }

    public double getRotationRadians() {
        return rotationRadians;
    }

    public boolean isFiring() {
        return firing;
    }

    public int getScore() {
        return score;
    }

    public int getColorRgb() {
        return colorRgb;
    }

    public double getExplosionTimer() {
        return explosionTimer;
    }
}
