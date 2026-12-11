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

    // Sons de Tir réflexe : l'alerte de l'intrus est dans le pack, le pop réutilise celui du bon bloc, le reste est vanilla.
    public static final String TIR_WARNING = "dulia:tir.warning";
    /** Une cible sort de sa capsule : le même pop que Le bon bloc. */
    public static final String TIR_POP = BONBLOC_POP;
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
}
