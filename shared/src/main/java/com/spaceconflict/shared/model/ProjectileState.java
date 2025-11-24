package com.spaceconflict.shared.model;

import java.io.Serializable;
import java.util.UUID;

/**
 * Represents a projectile fired by a player's ship.
 */
public final class ProjectileState implements Serializable {
    private static final long serialVersionUID = 1L;
    private final int id;
    private final UUID ownerId;
    private final Vector2D position;
    private final Vector2D velocity;
    private final double radius;

    public ProjectileState(int id,
                           UUID ownerId,
                           Vector2D position,
                           Vector2D velocity,
                           double radius) {
        this.id = id;
        this.ownerId = ownerId;
        this.position = position;
        this.velocity = velocity;
        this.radius = radius;
    }

    public int getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public Vector2D getPosition() {
        return position;
    }

    public Vector2D getVelocity() {
        return velocity;
    }

    public double getRadius() {
        return radius;
    }
}
