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

    /**
     * Infection : une arène fermée avec obstacles. Il suffit d'y poser les spawns des joueurs et le point spectateur
     * (les types par défaut) : l'épreuve ne modifie aucun bloc.
     */
    public static final String INFECTION = "infection";

    /**
     * Sumo : une plateforme (deux coins, debout sur ses deux blocs d'angle) qui rétrécit pendant l'épreuve, 15 spawns
     * posés dessus et le point spectateur. La plateforme est remise à neuf à la fin.
     */
    public static final String SUMO = "sumo";

    /** Sumo, facultatif : deux coins d'une zone d'élimination (un joueur qui y entre est éliminé), en plus de la chute. */
    public static final String SUMO_ZONE_COIN = "elimination_coin";

    public static final String ARENE_COIN = "arene_coin";
    public static final String BON_BLOC_SPAWN = "bonbloc_spawn";

    /**
     * Les coffres de mémoire : des coffres (vrais blocs) posés par l'admin, un point « coffre » debout sur chacun.
     * On pose le maximum (60, pour 15 joueurs × 4) ; la partie utilise les premiers posés : joueurs × 4 (au moins 16), dans l'ordre de pose.
     */
    public static final String COFFRES = "coffres";

    public static final String COFFRE = "coffre";
    public static final int COFFRES_MAX = 60;

    /**
     * Trouve ton bloc : jusqu'à 5 rangées de 15 blocs. Chaque rangée a un premier bloc, un dernier bloc (le sens et la
     * longueur s'en déduisent) et la place du joueur actif devant elle. Les joueurs attendent sur leurs spawns.
     * Les 3 premières rangées sont obligatoires, les rangées 4 et 5 s'ajoutent si elles sont posées en entier.
     */
    public static final String TROUVE_BLOC = "trouve_bloc";

    public static final int TROUVE_BLOC_ROWS = 5;
    public static final int TROUVE_BLOC_REQUIRED_ROWS = 3;

    public static String rowStart(int row) {
        return "rangee" + row + "_debut";
    }

    public static String rowEnd(int row) {
        return "rangee" + row + "_fin";
    }

    public static String rowPlace(int row) {
        return "rangee" + row + "_place";
    }

    /**
     * L'escalier de la minorité : un panneau vertical d'un bloc d'épaisseur, délimité par deux coins (clic de la blaze rod
     * sur le bloc du coin) : la rangée du bas porte les têtes, les 20 rangées au-dessus sont les marches. 29 blocs de
     * long portent 15 colonnes ; avec moins de joueurs les colonnes sont centrées. Les joueurs apparaissent sur les spawns.
     */
    public static final String ESCALIER = "escalier";

    public static final String MUR_COIN = "mur_coin";

    /**
     * Chrono caché : tous les joueurs sont invisibles dans une même cage (un seul point d'apparition). Devant le panneau
     * d'affichage, un pupitre par joueur (15) : le point « pupitre » est l'endroit où se tient son mannequin (dans le
     * sens du regard), le point « levier » est le vrai levier posé devant lui (le plus proche du pupitre), et le point « score » (facultatif) est le centre du texte des résultats, le plus proche du pupitre ; sans lui, le texte flotte au-dessus du mannequin.
     */
    public static final String CHRONO = "chrono";

    public static final String CHRONO_PUPITRE = "pupitre";
    public static final String CHRONO_LEVIER = "levier";
    public static final String CHRONO_SCORE = "score";
    public static final String CHRONO_OBJECTIF = "objectif";
    public static final String CHRONO_TEMPS = "temps";
    public static final String CHRONO_TEMPS2 = "temps2";

    public static String plancherCorner(int floor) {
        return "plancher" + floor + "_coin";
    }

    /**
     * Tir réflexe : 15 coussins du pas de tir (blocs où les joueurs sont assis) et une seule position de cible, la même à chaque fois :
     * un point d'apparition en hauteur (la cible tombe avec la gravité) et, en dessous, le bloc de trappe où elle
     * atterrit. À la fin de sa présence la trappe s'ouvre et la cible tombe.
     */
    public static final String TIR_REFLEXE = "tir_reflexe";

    /** Le coussin d'un joueur : un bloc sur lequel il est téléporté assis, sans pouvoir se relever. */
    public static final String TIR_COUSSIN = "coussin";
    public static final String TIR_CIBLE_SPAWN = "cible_apparition";
    public static final String TIR_CIBLE_TRAPPE = "cible_trappe";

    /**
     * Le couloir des portes : une plateforme de départ (les spawns) puis, pour chaque rangée, trois portes (deux coins
     * par porte, posés sur les blocs de deux coins opposés de l'embrasure) et le sol de la section qui précède la rangée (deux coins,
     * debout sur le sol à chaque coin ; la section 1 est la plateforme de départ). Un point d'arrivée récupère ceux qui
     * ont traversé la dernière rangée. Seules les trois premières rangées sont obligatoires : les suivantes servent
     * quand elles sont posées en entier (document : 10 rangées au plus, selon le nombre de joueurs).
     */
    public static final String COULOIR = "couloir";

    public static final String COULOIR_ARRIVEE = "arrivee";
    public static final int COULOIR_ROWS = 10;
    public static final int COULOIR_REQUIRED_ROWS = 3;
    public static final int COULOIR_DOORS = 3;

    /** Les deux coins de la porte {@code door} (de 1 à 3) de la rangée {@code row} (de 1 à 10). */
    public static String couloirDoor(int row, int door) {
        return "porte" + row + "_" + door + "_coin";
    }

    /** Ancien format (un point par porte, avant les zones) : plus lu, mais signalé par le verify pour qu'on les repose. */
    public static String couloirLegacyDoor(int row) {
        return "porte" + row;
    }

    /** Les deux coins du sol de la section {@code row}, celle qu'on traverse avant la rangée {@code row}. */
    public static String couloirPanel(int row) {
        return "panneau_" + row;
    }

    public static String couloirSection(int row) {
        return "section" + row + "_coin";
    }

    /**
     * Les deux coins du décor de la rangée {@code row} (portes, murs, tout ce qui la compose). Si la rangée n'est pas jouée
     * (peu de joueurs), ce volume est vidé au lancement puis remis à la fin. Facultatif.
     */
    public static String couloirDecor(int row) {
        return "decor" + row + "_coin";
    }

    /**
     * Woolbow : les joueurs sont placés sur leurs spawns, face à une zone d'apparition des ballons posée avec deux coins
     * (debout à deux coins opposés du volume : les ballons y apparaissent à des positions aléatoires).
     */
    public static final String WOOLBOW = "woolbow";

    public static final String WOOLBOW_COIN = "ballons_coin";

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
        if (SUMO.equals(gameId)) {
            return List.of(
                    PointType.block(ARENE_COIN, "Plateforme : coin", 2, false),
                    new PointType(SPAWN, "Spawn joueur", MAX_PLAYERS),
                    PointType.block(SUMO_ZONE_COIN, "Zone d'élimination : coin (le joueur debout dessus est éliminé aussi)", 2, true),
                    new PointType(SPECTATEUR, "Point spectateur", 1));
        }
        if (TIR_REFLEXE.equals(gameId)) {
            return List.of(
                    PointType.block(TIR_COUSSIN, "Coussin du pas de tir (bloc)", MAX_PLAYERS, false),
                    new PointType(TIR_CIBLE_SPAWN, "Cible : apparition (en hauteur)", 1),
                    PointType.block(TIR_CIBLE_TRAPPE, "Cible : trappe (où elle atterrit)", 1, false),
                    new PointType(SPECTATEUR, "Point spectateur", 1));
        }
        if (WOOLBOW.equals(gameId)) {
            return List.of(
                    new PointType(SPAWN, "Spawn joueur", MAX_PLAYERS),
                    new PointType(WOOLBOW_COIN, "Zone des ballons : coin", 2),
                    new PointType(SPECTATEUR, "Point spectateur", 1));
        }
        if (COFFRES.equals(gameId)) {
            return List.of(
                    new PointType(SPAWN, "Spawn joueur", MAX_PLAYERS),
                    PointType.block(COFFRE, "Coffre", COFFRES_MAX, false),
                    new PointType(SPECTATEUR, "Point spectateur", 1));
        }
        if (TROUVE_BLOC.equals(gameId)) {
            List<PointType> types = new java.util.ArrayList<>();
            types.add(new PointType(SPAWN, "Spawn joueur (attente)", MAX_PLAYERS));
            for (int row = 1; row <= TROUVE_BLOC_ROWS; row++) {
                boolean optional = row > TROUVE_BLOC_REQUIRED_ROWS;
                types.add(PointType.block(rowStart(row), "Rangée " + row + " : premier bloc", 1, optional));
                types.add(PointType.block(rowEnd(row), "Rangée " + row + " : dernier bloc", 1, optional));
                types.add(new PointType(rowPlace(row), "Rangée " + row + " : place du joueur", 1, optional));
            }
            types.add(new PointType(SPECTATEUR, "Point spectateur", 1));
            return types;
        }
        if (ESCALIER.equals(gameId)) {
            return List.of(
                    new PointType(SPAWN, "Spawn joueur", MAX_PLAYERS),
                    PointType.block(MUR_COIN, "Panneau : coin (bas puis haut, 21 blocs de haut)", 2, false),
                    new PointType(SPECTATEUR, "Point spectateur", 1));
        }
        if (CHRONO.equals(gameId)) {
            return List.of(
                    new PointType(SPAWN, "Spawn des joueurs (dans la cage, un seul point)", 1),
                    new PointType(CHRONO_PUPITRE, "Pupitre : où se tient le mannequin (regard vers le levier)", MAX_PLAYERS),
                    PointType.block(CHRONO_LEVIER, "Levier devant le mannequin (bloc)", MAX_PLAYERS, false),
                    new PointType(CHRONO_SCORE, "Texte du score devant le pupitre (centre du texte, pose-le en regardant vers ceux qui le liront, optionnel)", MAX_PLAYERS, true),
                    new PointType(CHRONO_OBJECTIF, "Affichage de l'objectif (centre du texte, à hauteur d'yeux ; pose-le en regardant vers les joueurs qui le liront)", 1),
                    new PointType(CHRONO_TEMPS, "Affichage du chrono en cours (centre du texte, pose-le en regardant vers ceux qui le liront)", 1),
                    new PointType(CHRONO_TEMPS2, "Second affichage du même chrono (facultatif)", 1, true),
                    new PointType(SPECTATEUR, "Point spectateur", 1));
        }
        if (COULOIR.equals(gameId)) {
            List<PointType> types = new java.util.ArrayList<>();
            types.add(new PointType(SPAWN, "Spawn joueur (plateforme de départ)", MAX_PLAYERS));
            types.add(PointType.block(COULOIR_ARRIVEE, "Arrivée : coin de la zone (bloc)", 2, false));
            for (int row = 1; row <= COULOIR_ROWS; row++) {
                boolean optional = row > COULOIR_REQUIRED_ROWS;
                for (int door = 1; door <= COULOIR_DOORS; door++) {
                    types.add(PointType.block(couloirDoor(row, door), "Rangée " + row + " : coin de la porte " + door + " (bloc en bas, puis bloc en haut de l'embrasure)", 2, optional));
                }
                types.add(PointType.block(couloirSection(row), "Section " + row + " : coin du sol", 2, optional));
                types.add(PointType.block(couloirDecor(row), "Rangée " + row + " : coin du décor à retirer si la rangée n'est pas jouée (portes, murs ; un coin au sol, l'autre sur le bloc le plus haut ; facultatif)", 2, true));
                types.add(new PointType(couloirPanel(row), "Rangée " + row + " : panneau « Rangée " + row + "/N » (centre du texte, pose-toi à hauteur d'yeux en regardant vers ceux qui le liront, optionnel : sinon il est au-dessus des portes)", 1, true));
            }
            types.add(new PointType(SPECTATEUR, "Point spectateur", 1));
            return types;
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
        if (INFECTION.equals(gameId)) {
            return "Infection";
        }
        if (SUMO.equals(gameId)) {
            return "Sumo";
        }
        if (TIR_REFLEXE.equals(gameId)) {
            return "Tir réflexe";
        }
        if (WOOLBOW.equals(gameId)) {
            return "Woolbow";
        }
        if (COFFRES.equals(gameId)) {
            return "Les coffres de mémoire";
        }
        if (TROUVE_BLOC.equals(gameId)) {
            return "Trouve ton bloc";
        }
        if (ESCALIER.equals(gameId)) {
            return "L'escalier de la minorité";
        }
        if (CHRONO.equals(gameId)) {
            return "Chrono caché";
        }
        if (COULOIR.equals(gameId)) {
            return "Le couloir des portes";
        }
        return COMMUN.equals(gameId) ? "Salle du conseil" : gameId;
    }
}
