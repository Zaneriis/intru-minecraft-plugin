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

    /**
     * Le bon bloc : un sol d'arène (deux coins) où les joueurs jouent, un seul spawn, et des planchers (deux coins
     * chacun) posés ailleurs, hors d'accès. À chaque round un plancher est copié dans l'arène.
     */
    public static final String BON_BLOC = "bon_bloc";

    /** Nombre maximum de planchers ; seul le premier est obligatoire. */
    public static final int BON_BLOC_FLOORS = 6;

    public static final String ARENE_COIN = "arene_coin";
    public static final String BON_BLOC_SPAWN = "bonbloc_spawn";

    /**
     * Les coffres de mémoire : des coffres (vrais blocs) posés par l'admin, un point « coffre » debout sur chacun.
     * On pose le maximum (60, pour 15 joueurs × 4) ; la partie en tire joueurs × 4 (au moins 16) au hasard.
     */
    public static final String COFFRES = "coffres";

    public static final String COFFRE = "coffre";
    public static final int COFFRES_MAX = 60;

    public static String plancherCorner(int floor) {
        return "plancher" + floor + "_coin";
    }

    /**
     * Tir réflexe : 15 places du pas de tir (type « spawn »), puis des emplacements de cibles. Chaque emplacement a
     * un point d'apparition (dans la capsule), un point de sortie (le trou, où la cible devient visible) et le bloc de
     * trappe sous le point de chute ; les trois se correspondent dans l'ordre de pose.
     */
    public static final String TIR_REFLEXE = "tir_reflexe";

    public static final int TIR_SLOTS = 4;
    public static final String TIR_CIBLE_SPAWN = "cible_spawn";
    public static final String TIR_CIBLE_SORTIE = "cible_sortie";
    public static final String TIR_CIBLE_TRAPPE = "cible_trappe";

    /**
     * Un type de point : combien en poser pour que l'épreuve soit complète (c'est aussi le maximum). Un type
     * {@code optional} ne bloque jamais l'épreuve : s'il est posé en entier il est utilisé, sinon il est ignoré.
     */
    public record PointType(String id, String label, int needed, boolean optional, boolean onBlock) {

        public PointType(String id, String label, int needed) {
            this(id, label, needed, false, false);
        }

        public PointType(String id, String label, int needed, boolean optional) {
            this(id, label, needed, optional, false);
        }

        /**
         * Un point qui désigne un bloc (clic de la blaze rod sur le bloc) plutôt que la position du joueur
         * (totem). Le point est alors posé debout sur ce bloc.
         */
        public static PointType block(String id, String label, int needed, boolean optional) {
            return new PointType(id, label, needed, optional, true);
        }
    }

    public static List<PointType> types(String gameId) {
        if (COMMUN.equals(gameId)) {
            return List.of(
                    new PointType(CONSEIL_SPAWN, "Spawn du conseil", 1),
                    new PointType(CONSEIL_PLACE, "Place du conseil", MAX_PLAYERS),
                    new PointType(SPECTATEUR, "Point spectateur général", 1));
        }
        if (BON_BLOC.equals(gameId)) {
            List<PointType> types = new java.util.ArrayList<>();
            types.add(PointType.block(ARENE_COIN, "Arène : coin du sol", 2, false));
            types.add(new PointType(BON_BLOC_SPAWN, "Arène : spawn des joueurs", 1));
            for (int floor = 1; floor <= BON_BLOC_FLOORS; floor++) {
                types.add(PointType.block(plancherCorner(floor), "Plancher " + floor + " : coin", 2, floor > 1));
            }
            types.add(new PointType(SPECTATEUR, "Point spectateur", 1));
            return types;
        }
        if (TIR_REFLEXE.equals(gameId)) {
            return List.of(
                    new PointType(SPAWN, "Place du pas de tir", MAX_PLAYERS),
                    new PointType(TIR_CIBLE_SPAWN, "Cible : apparition (dans la capsule)", TIR_SLOTS),
                    new PointType(TIR_CIBLE_SORTIE, "Cible : sortie (le trou)", TIR_SLOTS),
                    PointType.block(TIR_CIBLE_TRAPPE, "Cible : trappe", TIR_SLOTS, false),
                    new PointType(SPECTATEUR, "Point spectateur", 1));
        }
        if (COFFRES.equals(gameId)) {
            return List.of(
                    new PointType(SPAWN, "Spawn joueur", MAX_PLAYERS),
                    PointType.block(COFFRE, "Coffre", COFFRES_MAX, false),
                    new PointType(SPECTATEUR, "Point spectateur", 1));
        }
        return List.of(new PointType(SPAWN, "Spawn joueur", MAX_PLAYERS), new PointType(SPECTATEUR, "Point spectateur", 1));
    }

    public static Optional<PointType> type(String gameId, String typeId) {
        return types(gameId).stream().filter(t -> t.id().equals(typeId)).findFirst();
    }

    public static String title(String gameId) {
        if (BON_BLOC.equals(gameId)) {
            return "Le bon bloc";
        }
        if (TIR_REFLEXE.equals(gameId)) {
            return "Tir réflexe";
        }
        if (COFFRES.equals(gameId)) {
            return "Les coffres de mémoire";
        }
        return COMMUN.equals(gameId) ? "Salle du conseil" : gameId;
    }
}
