package com.intrus.display;

/**
 * Trajectoire d'un faisceau en arc, de la tête d'un joueur à celle d'un autre : une ligne droite à laquelle on
 * ajoute une bosse en forme de cloche (qui monte au milieu et redescend aux deux bouts).
 */
public final class BeamPath {

    private BeamPath() {}

    /** Hauteur de la bosse au milieu, en blocs, pour une distance donnée (plus c'est loin, plus l'arc monte). */
    public static double arcHeight(double distance) {
        return Math.min(4.0, 0.8 + distance * 0.3);
    }

    /** Position du point à la fraction {@code t} (0 = départ, 1 = arrivée) du trajet ; renvoie {x, y, z}. */
    public static double[] point(double[] from, double[] to, double t) {
        double dx = to[0] - from[0];
        double dz = to[2] - from[2];
        double height = arcHeight(Math.sqrt(dx * dx + dz * dz));
        double bell = Math.exp(-Math.pow((t - 0.5) / 0.25, 2) / 2); // cloche centrée au milieu
        double edge = Math.exp(-2.0); // valeur de la cloche aux extrémités, retirée pour partir et finir à hauteur de tête
        double lift = height * Math.max(0, (bell - edge) / (1 - edge));
        return new double[] {from[0] + dx * t, from[1] + (to[1] - from[1]) * t + lift, from[2] + dz * t};
    }
}
