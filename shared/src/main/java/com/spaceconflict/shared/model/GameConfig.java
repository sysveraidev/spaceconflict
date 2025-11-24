package com.spaceconflict.shared.model;

/**
 * Immutable configuration constants shared between server and client.
 */
public final class GameConfig {

    public static final int MAX_PLAYERS = 10;
    public static final double WORLD_WIDTH = 1920.0;
    public static final double WORLD_HEIGHT = 1080.0;
    public static final double SHIP_RADIUS = 20.0;
    public static final double ASTEROID_RADIUS = 40.0;
    public static final double ASTEROID_SPEED = 80.0;
    public static final double PROJECTILE_RADIUS = 5.0;
    public static final double MAX_SHIP_SPEED = 400.0;
    public static final double PROJECTILE_SPEED = 600.0;
    public static final int TICK_RATE = 60;

    private GameConfig() {
        // Prevent instantiation.
    }
}
