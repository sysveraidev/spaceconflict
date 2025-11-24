package com.spaceconflict.server;

/**
 * Entry point for the Space Conflict authoritative game server.
 */
public final class SpaceConflictServer {

    private SpaceConflictServer() {
    }

    public static void main(String[] args) {
        ServerConfiguration configuration = ServerConfiguration.defaultConfig();
        GameServer server = new GameServer(configuration);
        Runtime.getRuntime().addShutdownHook(new Thread(server::shutdownGracefully));
        server.start();
    }
}
