package com.intrus.arena;

/** Un point posé par l'admin : monde, position et orientation. */
public record Spot(String world, double x, double y, double z, float yaw, float pitch) {

    /** Distance au carré, ou {@link Double#MAX_VALUE} si les deux points ne sont pas dans le même monde. */
    public double distanceSquared(Spot other) {
        if (!world.equals(other.world)) {
            return Double.MAX_VALUE;
        }
        double dx = x - other.x;
        double dy = y - other.y;
        double dz = z - other.z;
        return dx * dx + dy * dy + dz * dz;
    }
}
