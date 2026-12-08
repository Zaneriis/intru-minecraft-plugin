package com.intrus.arena;

import java.util.List;
import java.util.Optional;

/**
 * Ce que l'admin doit poser pour chaque épreuve (document : « Ce qu'il faut poser »). On pose toujours le
 * maximum (15 joueurs) : le plugin n'utilise que ce dont il a besoin pour le nombre de joueurs de la partie.
 * Chaque épreuve réelle aura ses propres types quand elle sera codée ; en attendant, toutes partagent des spawns
 * de joueurs et un point spectateur.
 */
public final class ArenaDefinitions {

    private ArenaDefinitions() {}

    /** Identifiant de la salle du conseil, commune à toutes les épreuves. */
    public static final String COMMUN = "commun";

    public static final int MAX_PLAYERS = 15;

    public static final String CONSEIL_SPAWN = "conseil_spawn";
    public static final String CONSEIL_PLACE = "conseil_place";
    public static final String SPECTATEUR = "spectateur";
    public static final String SPAWN = "spawn";

    /** Un type de point : combien en poser pour que l'épreuve soit complète (c'est aussi le maximum). */
    public record PointType(String id, String label, int needed) {}

    public static List<PointType> types(String gameId) {
        if (COMMUN.equals(gameId)) {
            return List.of(
                    new PointType(CONSEIL_SPAWN, "Spawn du conseil", 1),
                    new PointType(CONSEIL_PLACE, "Place du conseil", MAX_PLAYERS),
                    new PointType(SPECTATEUR, "Point spectateur général", 1));
        }
        return List.of(new PointType(SPAWN, "Spawn joueur", MAX_PLAYERS), new PointType(SPECTATEUR, "Point spectateur", 1));
    }

    public static Optional<PointType> type(String gameId, String typeId) {
        return types(gameId).stream().filter(t -> t.id().equals(typeId)).findFirst();
    }

    public static String title(String gameId) {
        return COMMUN.equals(gameId) ? "Salle du conseil" : gameId;
    }
}
