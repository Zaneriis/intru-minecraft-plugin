package com.intrus.game;

import java.util.ArrayList;
import java.util.List;

/**
 * Vérifications avant {@code /intrus start} (document : « Vérification et lancement »). Un blocage refuse le
 * lancement ; un avertissement est passé outre par {@code /intrus start force}. Les vérifications sur les arènes
 * (salle du conseil, épreuves complètes) arrivent avec le kit de setup.
 */
public final class StartChecks {

    private StartChecks() {}

    public record Report(List<String> blockers, List<String> warnings) {

        public boolean canStart(boolean force) {
            return blockers.isEmpty() && (force || warnings.isEmpty());
        }
    }

    /**
     * @param players joueurs connectés, spectateurs exclus
     * @param withoutPack noms des joueurs qui n'ont pas accepté le pack (ignorés si le pack n'est pas exigé)
     * @param unknownPack noms des joueurs dont l'état du pack est inconnu (déjà connectés quand le plugin s'est
     *     activé) : un avertissement, que {@code /intrus start force} permet de passer
     */
    public static Report check(
            int players, int min, int max, boolean packRequired, List<String> withoutPack, List<String> unknownPack) {
        List<String> blockers = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        if (players < min) {
            blockers.add("Il faut au moins " + min + " joueurs connectés, spectateurs exclus (il y en a " + players + ").");
        }
        if (players > max) {
            blockers.add("Il y a trop de joueurs : " + max + " au maximum, spectateurs exclus (il y en a " + players + ").");
        }
        if (packRequired && !withoutPack.isEmpty()) {
            blockers.add("Pack de ressources non accepté par : " + String.join(", ", withoutPack) + ".");
        }
        if (packRequired && !unknownPack.isEmpty()) {
            warnings.add("État du pack de ressources inconnu pour : " + String.join(", ", unknownPack)
                    + " (plugin rechargé ; il se met à jour à leur prochaine reconnexion).");
        }
        return new Report(blockers, warnings);
    }
}
