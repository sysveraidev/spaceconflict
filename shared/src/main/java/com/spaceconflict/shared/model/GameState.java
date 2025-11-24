package com.spaceconflict.shared.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.Collections;
import java.util.List;

/**
 * Immutable snapshot of the entire game state shared with clients.
 */
public final class GameState implements Serializable {
    private static final long serialVersionUID = 1L;
    private final Instant timestamp;
    private final List<PlayerState> players;
    private final List<AsteroidState> asteroids;
    private final List<ProjectileState> projectiles;

    public GameState(Instant timestamp,
                     List<PlayerState> players,
                     List<AsteroidState> asteroids,
                     List<ProjectileState> projectiles) {
        this.timestamp = timestamp;
        this.players = List.copyOf(players);
        this.asteroids = List.copyOf(asteroids);
        this.projectiles = List.copyOf(projectiles);
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public List<PlayerState> getPlayers() {
        return Collections.unmodifiableList(players);
    }

    public List<AsteroidState> getAsteroids() {
        return Collections.unmodifiableList(asteroids);
    }

    public List<ProjectileState> getProjectiles() {
        return Collections.unmodifiableList(projectiles);
    }
}
