package com.intrus.display;

/** Clés des sons du pack de ressources (namespace {@code dulia}, voir {@code sounds.json} du pack). */
public final class Sounds {

    private Sounds() {}

    public static final String ROLE = "dulia:intrus.role";
    public static final String WHEEL_TICK = "dulia:wheel.tick";
    public static final String WHEEL_STOP = "dulia:wheel.stop";
    public static final String FADE_WHOOSH = "dulia:fade.whoosh";
    public static final String VOTE_CALL = "dulia:vote.call";
    public static final String REVEAL = "dulia:reveal.sting";
    public static final String POINTS_TRANSFER = "dulia:points.transfer";
    public static final String VICTORY = "dulia:game.victory";
    public static final String VOTE_CAST = "dulia:vote.cast";
    public static final String RULES = "dulia:rules.sting";
    public static final String READY_ON = "dulia:ready.on";
    public static final String READY_OFF = "dulia:ready.off";
    /** Son d'attente joué quand tous sont prêts, avant le 3, 2, 1. */
    public static final String PRE_CHRONO = "dulia:epreuve.pre_chrono";
    /** Départ de l'épreuve : la voix et l'effet « Go » se jouent ensemble. */
    public static final String START_VOICE = "dulia:epreuve.start_voice";
    public static final String START_GO = "dulia:epreuve.start_go";
    /** Fin de l'épreuve : l'effet et la voix se jouent ensemble. */
    public static final String END_SFX = "dulia:epreuve.end_sfx";
    public static final String END_VOICE = "dulia:epreuve.end_voice";
    /** Le présentateur qui parle (une phrase, environ 1,85 s). */
    public static final String PRESENTER_TALK = "dulia:presenter.talk";

    /** Voix qui dit le chiffre {@code n} (de 1 à 10), pour chaque seconde d'un chrono. */
    public static String voice(int n) {
        if (n < 1 || n > 10) {
            throw new IllegalArgumentException("voix de 1 à 10 seulement : " + n);
        }
        return "dulia:voice." + n;
    }
    // Sons propres au bon bloc : annonce, pop et notification ont leur fichier ; le tic garde un repli vanilla.
    public static final String BONBLOC_ANNOUNCE = "dulia:bonbloc.announce";
    /** Un tic par seconde entre l'annonce du bloc et la disparition du sol (note block « hat »). */
    public static final String BONBLOC_TICK = "dulia:bonbloc.tick";
    /** Notification positive, 2 s après la disparition du sol. */
    public static final String BONBLOC_NOTIF = "dulia:bonbloc.notif";
    /** Disparition du sol (seul son : le bruit de lave a été retiré). */
    public static final String BONBLOC_POP = "dulia:bonbloc.pop";
    public static final String BONBLOC_FALL = "dulia:bonbloc.fall";

    // Sons propres à l'Infection (voir intrus/SONS.md).
    /** Un battement de cœur, de plus en plus rapide pendant les 30 dernières secondes (repli vanilla : battement du Warden). */
    public static final String INFECTION_HEARTBEAT = "dulia:infection.heartbeat";
    /** Un joueur vient d'être infecté : conversion d'un villageois zombie. */
    public static final String INFECTION_CONVERT = "minecraft:entity.zombie_villager.converted";


    // Sons du Sumo (repris de Celestia et Champi) ; les autres sons sont ceux du Bon bloc (voir intrus/SONS.md).
    /** Annonce de la réduction de la plateforme, jouée à tous au début du clignotement (7 s). */
    public static final String SUMO_SHRINK = "dulia:sumo.shrink";
    /** Un joueur tombe de la plateforme : entendu de tous. */
    public static final String SUMO_KILL = "dulia:sumo.kill";
    /** Un joueur gagne +0,25 de recul (tous les 25 coups) : entendu de lui seul. */
    public static final String SUMO_LEVEL_UP = "minecraft:block.amethyst_block.resonate";

    // Son de Tir réflexe : l'alerte de l'intrus est un son vanilla joué directement (pas de clé du pack).
    /** Le « non » d'un villageois : l'intrus l'entend 0,2 s avant chaque villageois. */
    public static final String TIR_WARNING = "minecraft:entity.villager.no";
    public static final String TIR_TRAP = "minecraft:block.wooden_trapdoor.open";
    public static final String TIR_HIT = "minecraft:entity.arrow.hit_player";
    public static final String TIR_VILLAGER_HURT = "minecraft:entity.villager.hurt";
    public static final String TIR_MISS = "minecraft:block.note_block.basedrum";

    // Sons des coffres de mémoire (replis vanilla dans sounds.json).
    /** Un joueur commence à crocheter un coffre. */
    public static final String COFFRES_UNLOCK = "dulia:coffres.unlock";
    /** Le coffre s'ouvre et son contenu surgit : entendu de tous. */
    public static final String COFFRES_OPEN = "dulia:coffres.open";
    /** Pommes gagnées : entendu du joueur. */
    public static final String COFFRES_GAIN = "dulia:coffres.gain";
    /** Chair putréfiée : entendu du joueur. */
    public static final String COFFRES_LOSS = "dulia:coffres.loss";
    /** Note de l'intrus quand il vise un coffre de pommes ; la hauteur donne le nombre de pommes. */
    public static final String COFFRES_HINT = "dulia:coffres.hint";

    // Sons de L'escalier de la minorité (voir intrus/SONS.md).
    /** Roulement de « Dépouillement… » : un coup de caisse claire toutes les 2 ticks pendant 1 s (repli vanilla dans sounds.json). */
    public static final String ESCALIER_DRUMROLL = "dulia:escalier.drumroll";
    /** Note de bloc musical jouée à chaque case qui se remplit ; la hauteur monte avec la case (1 à 20). */
    public static final String ESCALIER_NOTE = "minecraft:block.note_block.harp";

    // Sons de Chrono caché (replis vanilla dans sounds.json).
    /** Bip de chaque seconde de 0 à 4, pour tous. */
    public static final String CHRONO_SECOND = "dulia:chrono.second";
    /** Le chrono disparaît à 5 s : son « mystère », différent du bip. */
    public static final String CHRONO_HIDDEN = "dulia:chrono.hidden";
    /** Pouvoir de l'intrus : tic-tac discret à chaque seconde pleine, pour lui seul. */
    public static final String CHRONO_TICK = "dulia:chrono.tick";
    /** Clic du bouton quand le joueur appuie. */
    public static final String CHRONO_PRESS = "minecraft:block.stone_button.click_on";

    // Sons du couloir des portes (replis vanilla dans sounds.json).
    /** Bonne porte : carillon clair, entendu du joueur. */
    public static final String COULOIR_GOOD = "dulia:couloir.good";
    /** Les blocs de la section suivante se fissurent. */
    public static final String COULOIR_CRACK = "dulia:couloir.crack";
    /** Éboulement : une section du sol disparaît. */
    public static final String COULOIR_COLLAPSE = "dulia:couloir.collapse";
    // Sons de Trouve ton bloc (replis vanilla dans sounds.json). L'appel du tour réutilise bonbloc.announce, le succès bonbloc.notif, le raté tir « basedrum ».
    /** Note discrète de l'intrus quand il vise son propre bloc. */
    public static final String TROUVEBLOC_HINT = "dulia:trouvebloc.hint";
    /** Un bloc se casse et révèle une tête (vanilla, joué depuis le bloc). */
    public static final String TROUVEBLOC_REVEAL = "minecraft:block.stone.break";

    // Sons de Woolbow.
    /** Un ballon éclate : son de laine cassée joué à l'endroit du ballon (événement du pack, qui renvoie au son vanilla). */
    public static final String WOOLBOW_POP = "dulia:woolbow.pop";
    /** Le tireur éclate une bonne couleur : entendu de lui seul. */
    public static final String WOOLBOW_HIT = "minecraft:entity.arrow.hit_player";
    /** Le tireur éclate un ballon malus : entendu de lui seul. */
    public static final String WOOLBOW_MALUS = "minecraft:block.note_block.bass";
    /** Fin d'une manche (pas la dernière) : le son de niveau gagné de Celestia. */
    public static final String WOOLBOW_ROUND_END = "minecraft:entity.player.levelup";
}
