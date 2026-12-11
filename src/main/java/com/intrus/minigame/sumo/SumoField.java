package com.intrus.minigame.sumo;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * Tout ce que le Sumo demande au monde : plateforme, recul, protections, pieds lourds de l'intrus.
 * {@link BukkitSumoField} l'adapte à Paper ; les tests utilisent une version simulée.
 */
public interface SumoField {

    /** Ce que le monde signale à l'épreuve. */
    interface Events {

        /** {@code attacker} a frappé {@code victim} (les dégâts sont déjà annulés par le monde). */
        void hit(UUID attacker, UUID victim);

        /** Un joueur a fait un clic droit avec l'objet de sa seconde main (les pieds lourds de l'intrus). */
        void toggle(UUID player);

        /** Un joueur de l'épreuve se déconnecte. */
        void left(UUID player);
    }

    void listen(Events events);

    /** Ni dégâts, ni faim, inventaire verrouillé : pour tous les joueurs de l'épreuve. */
    void protect(Collection<UUID> players);

    /** Lit la plateforme posée par l'admin et garde son état d'origine ; faux si elle est introuvable ou invalide. */
    boolean capture();

    /** Donne à l'intrus l'objet des pieds lourds, dans sa seconde main (invisible pour les autres), pouvoir coupé. */
    void giveHeavyFeet(UUID intrus);

    /** Allume ou éteint l'aspect enchanté de l'objet des pieds lourds. */
    void setHeavyFeet(UUID player, boolean on);

    /** Repousse {@code victim} loin de {@code attacker} avec cette force (0,4 = un coup normal). */
    void knock(UUID attacker, UUID victim, double strength);

    /** Vrai s'il reste au moins une couche à retirer (sinon plus de compte à rebours de réduction). */
    boolean hasNextShrink();

    /** Prépare la prochaine couche à retirer : rend le nombre de colonnes concernées, 0 s'il n'en reste plus. */
    int nextShrink();

    /** Fait clignoter la couche annoncée : rouge ({@code red}) ou son aspect d'origine. */
    void blink(boolean red);

    /** Retire la couche annoncée. */
    void removeShrink();

    /** Ceux de {@code alive} qui sont passés sous la plateforme (ou qui ne sont plus connectés). */
    Set<UUID> fallen(Collection<UUID> alive);

    /** Un joueur éliminé regarde la suite depuis le point spectateur. */
    void spectate(UUID player);

    /** Fin de l'épreuve : plateforme remise à neuf, inventaires et protections rendus. */
    void cleanup();
}
