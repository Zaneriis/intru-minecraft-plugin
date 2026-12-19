package com.intrus.minigame.bonbloc;

import com.intrus.arena.Spot;

/**
 * Le sol d'une map : un pavé de blocs défini par deux coins posés par l'admin, debout sur le sol à chaque coin. Les
 * blocs du sol sont ceux sous les pieds : la hauteur va du plus bas au plus haut des deux coins (un relief se pose
 * en se plaçant sur son point le plus bas et sur son point le plus haut).
 */
public record Region(String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    public static Region of(Spot a, Spot b) {
        int ay = (int) Math.floor(a.y()) - 1;
        int by = (int) Math.floor(b.y()) - 1;
        return new Region(
                a.world(),
                Math.min((int) Math.floor(a.x()), (int) Math.floor(b.x())),
                Math.min(ay, by),
                Math.min((int) Math.floor(a.z()), (int) Math.floor(b.z())),
                Math.max((int) Math.floor(a.x()), (int) Math.floor(b.x())),
                Math.max(ay, by),
                Math.max((int) Math.floor(a.z()), (int) Math.floor(b.z())));
    }

    public int sizeX() {
        return maxX - minX + 1;
    }

    public int sizeY() {
        return maxY - minY + 1;
    }

    public int sizeZ() {
        return maxZ - minZ + 1;
    }

    /** Vrai si les deux pavés se recouvrent (dans le même monde). */
    public boolean intersects(Region other) {
        return world.equals(other.world)
                && minX <= other.maxX && other.minX <= maxX
                && minY <= other.maxY && other.minY <= maxY
                && minZ <= other.maxZ && other.minZ <= maxZ;
    }

    /** Vrai si les deux pavés ont les mêmes dimensions (condition pour copier l'un dans l'autre). */
    public boolean sameSize(Region other) {
        return sizeX() == other.sizeX() && sizeY() == other.sizeY() && sizeZ() == other.sizeZ();
    }

    public long cells() {
        return (long) sizeX() * sizeY() * sizeZ();
    }

    /** Un joueur dont les pieds passent sous cette hauteur est éliminé : deux blocs sous le sol le plus bas. */
    public double eliminationY() {
        return minY - 1;
    }

    /** Vrai si le bloc où se trouve ce point (pieds d'un joueur par exemple) est dans le pavé. */
    public boolean contains(double x, double y, double z) {
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y);
        int bz = (int) Math.floor(z);
        return bx >= minX && bx <= maxX && by >= minY && by <= maxY && bz >= minZ && bz <= maxZ;
    }

    /**
     * Vrai si un joueur dont les pieds sont à ce point est dans le pavé ou debout dessus : le bloc au-dessus du pavé
     * compte aussi, pour qu'un joueur qui marche sur une zone d'élimination y soit pris (ses pieds sont alors à
     * {@code maxY + 1}).
     */
    public boolean containsStanding(double x, double y, double z) {
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y);
        int bz = (int) Math.floor(z);
        return bx >= minX && bx <= maxX && by >= minY && by <= maxY + 1 && bz >= minZ && bz <= maxZ;
    }
}
