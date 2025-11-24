package com.spaceconflict.server;

/**
 * Holds runtime configuration for the game server.
 */
public record ServerConfiguration(int port, int tickRate) {

    public static ServerConfiguration defaultConfig() {
        return new ServerConfiguration(5000, 60);
    }
}
