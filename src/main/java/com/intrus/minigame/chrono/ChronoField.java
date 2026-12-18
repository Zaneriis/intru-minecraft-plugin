package com.intrus.minigame.chrono;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tout ce que Chrono caché demande au monde : cage, pupitres et leviers, panneau d'affichage, textes au-dessus des têtes.
 * {@link BukkitChronoField} l'adapte à Paper ; les tests utilisent une version simulée.
 */
public interface ChronoField {

    /** Ce que le monde raconte à l'épreuve : un joueur utilise son objet pour arrêter son chrono. */
    interface Events {
        void press(UUID player);
    }

    /** La cage, les pupitres, les leviers et le panneau sont-ils posés et utilisables ? */
    boolean usable();

    /** Le tick serveur courant : l'appui est daté au tick où le serveur le reçoit. */
    long currentTick();

    /** Un instant en millisecondes (horloge réelle) : l'appui est daté au centième près, pas au tick. */
    default long currentMillis() {
        return currentTick() * ChronoRules.TICK_MS;
    }

    /** Arrivée : protège les joueurs, les rend invisibles dans la cage, et leur attribue un pupitre (mannequin et levier). */
    void equip(List<UUID> players);

    void listen(Events events);

    /** Début de l'épreuve (après le « prêt ») : l'inventaire est mis de côté et l'objet d'arrêt est donné. */
    default void arm() {}

    /** L'appui d'un joueur est pris en compte : son mannequin abaisse le levier devant lui. */
    default void showPress(UUID player) {}

    /** Nouvelle manche : les leviers reviennent en position haute. */
    default void resetPresses() {}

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
