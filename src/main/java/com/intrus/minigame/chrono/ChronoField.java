package com.intrus.minigame.chrono;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tout ce que Chrono caché demande au monde : cabines et boutons, panneau d'affichage, textes au-dessus des têtes.
 * {@link BukkitChronoField} l'adapte à Paper ; les tests utilisent une version simulée.
 */
public interface ChronoField {

    /** Ce que le monde raconte à l'épreuve : un joueur appuie sur son bouton. */
    interface Events {
        void press(UUID player);
    }

    /** Les boutons et le panneau sont-ils posés et utilisables ? */
    boolean usable();

    /** Le tick serveur courant : l'appui est daté au tick où le serveur le reçoit. */
    long currentTick();

    /** Un instant en millisecondes (horloge réelle) : l'appui est daté au centième près, pas au tick. */
    default long currentMillis() {
        return currentTick() * ChronoRules.TICK_MS;
    }

    /** Arrivée : protège les joueurs et leur attribue le bouton de leur cabine (le plus proche d'eux). */
    void equip(List<UUID> players);

    void listen(Events events);

    /** Texte du panneau d'affichage : deux lignes (la seconde peut être vide). */
    void setPanel(String line1, String line2);

    /** Texte flottant au-dessus de la tête de chaque joueur (par exemple l'écart « +0,05 s »). */
    void showGaps(Map<UUID, String> labels);

    /** Retire les textes au-dessus des têtes. */
    void clearGaps();

    /** Fin : panneau et textes retirés, protections rendues. */
    void cleanup();

    /** Un joueur part : il n'est plus protégé. */
    default void release(UUID player) {}
}
