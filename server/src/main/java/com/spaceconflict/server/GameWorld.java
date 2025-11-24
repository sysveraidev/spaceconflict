package com.spaceconflict.server;

import com.spaceconflict.shared.model.AsteroidState;
import com.spaceconflict.shared.model.GameConfig;
import com.spaceconflict.shared.model.GameState;
import com.spaceconflict.shared.model.PlayerState;
import com.spaceconflict.shared.model.ProjectileState;
import com.spaceconflict.shared.model.Vector2D;
import com.spaceconflict.shared.net.InputUpdate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Iterator;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Authoritative simulation of the Space Conflict world. Handles player movement, projectile
 * updates, collision detection, scoring, and temporary power-ups such as the rapid fire bonus.
 */
final class GameWorld {

    private static final double ROTATION_SPEED_RAD_PER_SEC = Math.PI; // Half-turn per second.
    private static final double THRUST_ACCELERATION = 320.0;
    private static final double BASE_FIRE_COOLDOWN = 0.30; // seconds.
    private static final double DOUBLE_LASER_DURATION = 3.0;
    private static final double PROJECTILE_LIFETIME = 2.5;
    private static final double PLAYER_INVULNERABILITY = 1.0;
    private static final double RESPAWN_OFFSET = 0.0;

    private final Map<UUID, PlayerEntity> players = new HashMap<>();
    private final Map<UUID, InputState> inputs = new HashMap<>();
    private final List<ProjectileEntity> projectiles = new ArrayList<>();
    private final List<AsteroidEntity> asteroids = new ArrayList<>();

    private long nextProjectileId = 1;
    private long tick = 0;

    int getPlayerCount() {
        return players.size();
    }

    long getTick() {
        return tick;
    }

    void addPlayer(UUID playerId, String displayName) {
        Objects.requireNonNull(playerId, "playerId");
        Vector2D spawnPos = randomSpawnPosition();
        PlayerEntity entity = new PlayerEntity(playerId, displayName, spawnPos, randomColor());
        players.put(playerId, entity);
        inputs.put(playerId, InputState.neutral());
    }

    void removePlayer(UUID playerId) {
        players.remove(playerId);
        inputs.remove(playerId);
        projectiles.removeIf(projectile -> projectile.ownerId.equals(playerId));
    }

    void submitInput(InputUpdate update) {
        PlayerEntity player = players.get(update.getPlayerId());
        if (player == null) {
            return;
        }
        if (player.explosionTimer > 0.0) {
            return;
        }
        inputs.put(update.getPlayerId(), new InputState(
                clamp(update.getThrust(), 0.0, 1.0),
                clamp(update.getTurn(), -1.0, 1.0),
                update.isFiring(),
                update.getSequenceNumber()));
        player.lastReceivedInput = update.getSequenceNumber();
    }

    GameState update(double deltaSeconds) {
        tick++;
        updateAsteroids(deltaSeconds);
        updatePlayers(deltaSeconds);
        updateProjectiles(deltaSeconds);
        handleProjectileCollisions();
        handleAsteroidPlayerCollisions();
        return buildSnapshot();
    }

    private void ensureAsteroidsSeeded() {
        if (!asteroids.isEmpty()) {
            return;
        }
        for (int i = 0; i < 8; i++) {
            asteroids.add(randomAsteroid(i));
        }
    }

    private void updateAsteroids(double deltaSeconds) {
        ensureAsteroidsSeeded();
        for (AsteroidEntity asteroid : asteroids) {
            asteroid.position = wrapPosition(asteroid.position.add(asteroid.velocity.scale(deltaSeconds)));
        }
    }

    private void updatePlayers(double deltaSeconds) {
        for (PlayerEntity player : players.values()) {
            if (player.invulnerabilityTimer > 0.0) {
                player.invulnerabilityTimer = Math.max(0.0, player.invulnerabilityTimer - deltaSeconds);
            }
            if (player.explosionTimer > 0.0) {
                player.explosionTimer = Math.max(0.0, player.explosionTimer - deltaSeconds);
            }

            player.timeSinceLastShot += deltaSeconds;
            if (player.doubleLaserTimer > 0.0) {
                player.doubleLaserTimer = Math.max(0.0, player.doubleLaserTimer - deltaSeconds);
            }

            InputState input = inputs.getOrDefault(player.playerId, InputState.neutral());
            player.firing = input.firing;

            double throttle = input.thrust;
            if (throttle > 0) {
                Vector2D thrustVector = directionForAngle(player.rotation).scale(THRUST_ACCELERATION * throttle * deltaSeconds);
                player.velocity = player.velocity.add(thrustVector);
                player.velocity = clampVelocity(player.velocity);
            }

            if (Math.abs(input.turn) > 0) {
                player.rotation += input.turn * ROTATION_SPEED_RAD_PER_SEC * deltaSeconds;
                player.rotation = normalizeAngle(player.rotation);
            }

            if (player.firing && player.canFire()) {
                spawnProjectile(player);
            }

            player.position = wrapPosition(player.position.add(player.velocity.scale(deltaSeconds)));
        }
    }

    private void updateProjectiles(double deltaSeconds) {
        projectiles.removeIf(projectile -> {
            projectile.position = wrapPosition(projectile.position.add(projectile.velocity.scale(deltaSeconds)));
            projectile.lifetime -= deltaSeconds;
            return projectile.lifetime <= 0;
        });
        handleProjectileAsteroidCollisions();
    }

    private void handleProjectileCollisions() {
        List<ProjectileEntity> toRemove = new ArrayList<>();

        for (ProjectileEntity projectile : projectiles) {
            PlayerEntity owner = players.get(projectile.ownerId);
            if (owner == null) {
                toRemove.add(projectile);
                continue;
            }
            for (PlayerEntity target : players.values()) {
                if (target.playerId.equals(projectile.ownerId)) {
                    continue; // Cannot hit yourself.
                }
                if (target.invulnerabilityTimer > 0.0) {
                    continue;
                }
                double distanceSquared = distanceSquared(projectile.position, target.position);
                double combinedRadius = GameConfig.PROJECTILE_RADIUS + GameConfig.SHIP_RADIUS;
                if (distanceSquared <= combinedRadius * combinedRadius) {
                    registerKill(owner, target);
                    toRemove.add(projectile);
                    break;
                }
            }
        }

        if (!toRemove.isEmpty()) {
            projectiles.removeAll(toRemove);
        }
    }

    private void handleProjectileAsteroidCollisions() {
        List<ProjectileEntity> removeProjectiles = new ArrayList<>();
        List<AsteroidEntity> newFragments = new ArrayList<>();
        Iterator<AsteroidEntity> asteroidIterator = asteroids.iterator();
        while (asteroidIterator.hasNext()) {
            AsteroidEntity asteroid = asteroidIterator.next();
            for (ProjectileEntity projectile : projectiles) {
                double distanceSquared = distanceSquared(projectile.position, asteroid.position);
                double combinedRadius = GameConfig.PROJECTILE_RADIUS + asteroid.radius;
                if (distanceSquared <= combinedRadius * combinedRadius) {
                    removeProjectiles.add(projectile);
                    double newRadius = asteroid.radius * 0.6;
                    if (newRadius < 10.0) {
                        asteroidIterator.remove();
                    } else {
                        asteroid.radius = newRadius;
                        Vector2D perp = new Vector2D(-projectile.velocity.getY(), projectile.velocity.getX()).scale(0.1);
                        newFragments.add(new AsteroidEntity((int) (asteroid.id * 100 + newFragments.size() + 1),
                                asteroid.position.add(perp),
                                asteroid.velocity.add(perp),
                                newRadius));
                    }
                    break;
                }
            }
        }
        if (!newFragments.isEmpty()) {
            asteroids.addAll(newFragments);
        }
        if (!removeProjectiles.isEmpty()) {
            projectiles.removeAll(removeProjectiles);
        }
    }

    private void registerKill(PlayerEntity killer, PlayerEntity victim) {
        killer.totalKills++;
        killer.killsSinceBonus++;
        killer.score += 1;
        if (killer.killsSinceBonus >= 2) {
            killer.killsSinceBonus = 0;
            killer.doubleLaserTimer = DOUBLE_LASER_DURATION;
        }

        victim.position = randomSpawnPosition().add(new Vector2D(RESPAWN_OFFSET, RESPAWN_OFFSET));
        victim.velocity = new Vector2D(0, 0);
        victim.invulnerabilityTimer = PLAYER_INVULNERABILITY;
    }

    private GameState buildSnapshot() {
        List<PlayerState> playerStates = players.values().stream()
                .map(player -> new PlayerState(
                        player.playerId,
                        player.displayName,
                        player.position,
                        player.velocity,
                        player.rotation,
                        player.firing,
                        player.score,
                        player.colorRgb,
                        player.explosionTimer))
                .toList();

        List<AsteroidState> asteroidStates = asteroids.stream()
                .map(asteroid -> new AsteroidState(
                        asteroid.id,
                        asteroid.position,
                        asteroid.velocity,
                        asteroid.radius))
                .toList();

        List<ProjectileState> projectileStates = projectiles.stream()
                .map(projectile -> new ProjectileState(
                        (int) projectile.id,
                        projectile.ownerId,
                        projectile.position,
                        projectile.velocity,
                        GameConfig.PROJECTILE_RADIUS))
                .toList();

        return new GameState(
                Instant.now(),
                playerStates,
                asteroidStates,
                projectileStates);
    }

    private AsteroidEntity randomAsteroid(int id) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vector2D pos = randomSpawnPosition();
        double angle = random.nextDouble(Math.PI * 2);
        double speed = GameConfig.ASTEROID_SPEED * (0.6 + random.nextDouble() * 0.8);
        Vector2D vel = directionForAngle(angle).scale(speed);
        return new AsteroidEntity(id, pos, vel, GameConfig.ASTEROID_RADIUS);
    }

    private void spawnProjectile(PlayerEntity player) {
        player.timeSinceLastShot = 0.0;
        double heading = player.rotation;
        Vector2D direction = directionForAngle(heading);
        Vector2D spawnPosition = player.position.add(direction.scale(GameConfig.SHIP_RADIUS + GameConfig.PROJECTILE_RADIUS));
        Vector2D projectileVelocity = direction.scale(GameConfig.PROJECTILE_SPEED).add(player.velocity);
        if (player.doubleLaserTimer > 0.0) {
            Vector2D perp = new Vector2D(-direction.getY(), direction.getX()).scale(GameConfig.SHIP_RADIUS * 0.4);
            projectiles.add(new ProjectileEntity(nextProjectileId++, player.playerId, spawnPosition.add(perp), projectileVelocity));
            projectiles.add(new ProjectileEntity(nextProjectileId++, player.playerId, spawnPosition.subtract(perp), projectileVelocity));
        } else {
            ProjectileEntity projectile = new ProjectileEntity(nextProjectileId++, player.playerId, spawnPosition, projectileVelocity);
            projectiles.add(projectile);
        }
    }

    private Vector2D randomSpawnPosition() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double x = random.nextDouble(GameConfig.WORLD_WIDTH);
        double y = random.nextDouble(GameConfig.WORLD_HEIGHT);
        return new Vector2D(x, y);
    }

    private Vector2D wrapPosition(Vector2D position) {
        double x = wrapCoordinate(position.getX(), GameConfig.WORLD_WIDTH);
        double y = wrapCoordinate(position.getY(), GameConfig.WORLD_HEIGHT);
        return new Vector2D(x, y);
    }

    private double wrapCoordinate(double value, double max) {
        if (value < 0) {
            value += max;
            if (value < 0) {
                value = value % max + max;
            }
        } else if (value >= max) {
            value = value % max;
        }
        return value;
    }

    private Vector2D clampVelocity(Vector2D velocity) {
        double speedSquared = velocity.getX() * velocity.getX() + velocity.getY() * velocity.getY();
        double maxSpeed = GameConfig.MAX_SHIP_SPEED;
        if (speedSquared <= maxSpeed * maxSpeed) {
            return velocity;
        }
        double speed = Math.sqrt(speedSquared);
        double scale = maxSpeed / speed;
        return velocity.scale(scale);
    }

    private double normalizeAngle(double radians) {
        double twoPi = Math.PI * 2;
        double normalized = radians % twoPi;
        if (normalized <= -Math.PI) {
            normalized += twoPi;
        } else if (normalized > Math.PI) {
            normalized -= twoPi;
        }
        return normalized;
    }

    private Vector2D directionForAngle(double radians) {
        return new Vector2D(Math.cos(radians), Math.sin(radians));
    }

    private double distanceSquared(Vector2D a, Vector2D b) {
        double dx = a.getX() - b.getX();
        double dy = a.getY() - b.getY();
        return dx * dx + dy * dy;
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    long getLastProcessedInput(UUID playerId) {
        PlayerEntity player = players.get(playerId);
        return player != null ? player.lastReceivedInput : -1L;
    }

    private static final class PlayerEntity {
        private final UUID playerId;
        private final String displayName;
        private final int colorRgb;
        private Vector2D position;
        private Vector2D velocity = new Vector2D(0, 0);
        private double rotation;
        private boolean firing;
        private double timeSinceLastShot = BASE_FIRE_COOLDOWN;
        private double doubleLaserTimer;
        private double explosionTimer;
        private int score;
        private int killsSinceBonus;
        private int totalKills;
        private double invulnerabilityTimer;
        private long lastReceivedInput = -1L;

        private PlayerEntity(UUID playerId, String displayName, Vector2D spawnPosition, int colorRgb) {
            this.playerId = playerId;
            this.displayName = displayName == null || displayName.isBlank()
                    ? "Pilot-" + playerId.toString().substring(0, 5)
                    : displayName;
            this.position = spawnPosition;
            this.colorRgb = colorRgb;
        }

        private boolean canFire() {
            return timeSinceLastShot >= BASE_FIRE_COOLDOWN && explosionTimer <= 0.0;
        }
    }

    private static final class ProjectileEntity {
        private final long id;
        private final UUID ownerId;
        private Vector2D position;
        private final Vector2D velocity;
        private double lifetime = PROJECTILE_LIFETIME;

        private ProjectileEntity(long id, UUID ownerId, Vector2D position, Vector2D velocity) {
            this.id = id;
            this.ownerId = ownerId;
            this.position = position;
            this.velocity = velocity;
        }
    }

    private record InputState(double thrust, double turn, boolean firing, long sequenceNumber) {
        static InputState neutral() {
            return new InputState(0.0, 0.0, false, -1L);
        }
    }

    private static final class AsteroidEntity {
        private final int id;
        private Vector2D position;
        private final Vector2D velocity;
        private double radius;

        private AsteroidEntity(int id, Vector2D position, Vector2D velocity, double radius) {
            this.id = id;
            this.position = position;
            this.velocity = velocity;
            this.radius = radius;
        }
    }

    private int randomColor() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int r = 100 + random.nextInt(156);
        int g = 100 + random.nextInt(156);
        int b = 100 + random.nextInt(156);
        return (r << 16) | (g << 8) | b;
    }

    private void handleAsteroidPlayerCollisions() {
        for (PlayerEntity player : players.values()) {
            if (player.invulnerabilityTimer > 0.0 || player.explosionTimer > 0.0) {
                continue;
            }
            for (AsteroidEntity asteroid : asteroids) {
                double distanceSquared = distanceSquared(player.position, asteroid.position);
                double combinedRadius = asteroid.radius + GameConfig.SHIP_RADIUS;
                if (distanceSquared <= combinedRadius * combinedRadius) {
                    player.explosionTimer = 2.0;
                    player.position = randomSpawnPosition();
                    player.velocity = new Vector2D(0, 0);
                    player.invulnerabilityTimer = PLAYER_INVULNERABILITY;
                    break;
                }
            }
        }
    }
}
