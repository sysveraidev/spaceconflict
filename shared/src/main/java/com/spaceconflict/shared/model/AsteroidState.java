package com.spaceconflict.shared.model;

import java.io.Serializable;

/**
 * Represents a single asteroid in the world.
 */
public final class AsteroidState implements Serializable {
    private static final long serialVersionUID = 1L;
    private final int id;
    private final Vector2D position;
    private final Vector2D velocity;
    private final double radius;

    public AsteroidState(int id, Vector2D position, Vector2D velocity, double radius) {
        this.id = id;
        this.position = position;
        this.velocity = velocity;
        this.radius = radius;
    }

    public int getId() {
        return id;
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
