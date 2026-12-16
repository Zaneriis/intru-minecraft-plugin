package com.intrus.minigame.escalier;

/**
 * La géométrie du panneau (maquette « panneau de l'escalier ») : une colonne par joueur, une colonne vide entre deux
 * colonnes, 20 cases de haut au-dessus d'une rangée pour la tête. L'admin pose deux coins qui délimitent le panneau
 * dans un plan vertical ; les colonnes utilisées sont centrées. Du Java pur.
 */
public final class EscalierLayout {

    private EscalierLayout() {}

    /** Hauteur du panneau : la rangée des têtes plus les 20 cases. */
    public static final int HEIGHT = EscalierRules.STEPS_TO_WIN + 1;

    /** Nombre de colonnes que peut porter un panneau de cette longueur (une colonne + un blanc, sauf la dernière). */
    public static int capacity(int length) {
        return length <= 0 ? 0 : (length + 1) / 2;
    }

    /** Longueur minimale pour {@code players} colonnes. */
    public static int lengthFor(int players) {
        return Math.max(1, 2 * players - 1);
    }

    /**
     * Décalage (en blocs depuis le premier bloc de la longueur) de la colonne {@code index} quand {@code players}
     * colonnes sont utilisées sur un panneau de {@code length} blocs : les colonnes sont centrées.
     */
    public static int offset(int index, int players, int length) {
        int used = lengthFor(players);
        int start = Math.max(0, (length - used) / 2);
        return start + 2 * index;
    }

    /**
     * Dit pourquoi un pavé de cette taille ne convient pas, ou {@code null} s'il convient : il doit être plat (un bloc
     * d'épaisseur) et assez haut.
     */
    public static String problem(int sizeX, int sizeY, int sizeZ) {
        if (sizeX > 1 && sizeZ > 1) {
            return "les deux coins du mur doivent être dans un même plan vertical (un des côtés fait 1 bloc), le mur fait "
                    + sizeX + " × " + sizeZ + " au sol";
        }
        if (sizeY < HEIGHT) {
            return "le mur est trop bas : " + sizeY + " blocs de haut, il en faut " + HEIGHT + " (la rangée des têtes + 20 cases)";
        }
        return null;
    }
}
