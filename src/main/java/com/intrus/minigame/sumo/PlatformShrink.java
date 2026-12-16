package com.intrus.minigame.sumo;

import java.util.ArrayList;
import java.util.List;

/**
 * Comment la plateforme rétrécit : à chaque étape, une couche de colonnes est retirée sur chaque bord de l'axe X puis
 * de l'axe Z, jusqu'à ce qu'il ne reste qu'une colonne de large sur chaque axe. Une largeur paire ne disparaît jamais
 * tout à fait : à 2 de large, seul le bord du côté minimal est retiré. Du Java pur : le monde ne fait que retirer les
 * colonnes rendues.
 */
public final class PlatformShrink {

    /** Une colonne de blocs (toute la hauteur de la plateforme). */
    public record Column(int x, int z) {}

    private int minX;
    private int maxX;
    private int minZ;
    private int maxZ;

    public PlatformShrink(int minX, int maxX, int minZ, int maxZ) {
        this.minX = minX;
        this.maxX = maxX;
        this.minZ = minZ;
        this.maxZ = maxZ;
    }

    /** Vrai s'il reste au moins une couche à retirer. */
    public boolean hasNext() {
        return maxX > minX || maxZ > minZ;
    }

    /** Les colonnes de la prochaine couche (vide quand il ne reste qu'une colonne) ; la plateforme avance d'une étape. */
    public List<Column> next() {
        List<Column> columns = new ArrayList<>();
        int newMinX = minX;
        int newMaxX = maxX;
        int width = maxX - minX + 1;
        if (width > 1) {
            for (int z = minZ; z <= maxZ; z++) {
                columns.add(new Column(minX, z));
                if (width >= 3) {
                    columns.add(new Column(maxX, z));
                }
            }
            newMinX = minX + 1;
            if (width >= 3) {
                newMaxX = maxX - 1;
            }
        }
        int newMinZ = minZ;
        int newMaxZ = maxZ;
        int depth = maxZ - minZ + 1;
        if (depth > 1) {
            // Les coins déjà pris par le passage sur X sont exclus : x ne couvre que ce qui reste de la largeur.
            for (int x = newMinX; x <= newMaxX; x++) {
                columns.add(new Column(x, minZ));
                if (depth >= 3) {
                    columns.add(new Column(x, maxZ));
                }
            }
            newMinZ = minZ + 1;
            if (depth >= 3) {
                newMaxZ = maxZ - 1;
            }
        }
        minX = newMinX;
        maxX = newMaxX;
        minZ = newMinZ;
        maxZ = newMaxZ;
        return columns;
    }
}
