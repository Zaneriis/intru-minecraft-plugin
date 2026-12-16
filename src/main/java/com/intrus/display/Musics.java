package com.intrus.display;

import com.intrus.arena.ArenaDefinitions;
import java.util.Map;
import java.util.Optional;

/** Musique de fond de chaque épreuve : elle démarre au « Go » et boucle jusqu'à la fin de l'épreuve. */
public final class Musics {

    /**
     * @param key identifiant du son dans le pack
     * @param durationTicks durée du morceau en ticks : Minecraft ne boucle pas un son, il est relancé à ce rythme
     */
    public record Music(String key, long durationTicks) {}

    private Musics() {}

    /** « Spot the Sneak » (3 min 13,5 s) : Le bon bloc. */
    public static final Music SPOT_THE_SNEAK = new Music("dulia:music.spot_the_sneak", 3871);

    /** « Time Bomb » (3 min 0,1 s) : Tir réflexe. */
    public static final Music TIME_BOMB = new Music("dulia:music.time_bomb", 3602);

    /** « Glitching Through the Sky » (William Benckert, 3 min 30,3 s) : Sumo. */
    public static final Music GLITCHING_THROUGH_THE_SKY = new Music("dulia:music.glitching_through_the_sky", 4206);

    /** « Play Me Like That Video Game » (Josef Bel Habib, 1 min 31,6 s) : Woolbow, reprise de Celestia. */
    public static final Music PARTY_GAME_8BIT = new Music("dulia:music.party_game_8bit", 1831);

    /** « Ram Jam » (2 min 20 s) : Les coffres de mémoire. */
    public static final Music RAM_JAM = new Music("dulia:music.ram_jam", 2801);

    /** « Zombie Tag » (5 min 21,8 s) : Infection. */
    public static final Music ZOMBIE_TAG = new Music("dulia:music.zombie_tag", 6436);

    private static final Map<String, Music> BY_GAME =
            Map.of(ArenaDefinitions.BON_BLOC, SPOT_THE_SNEAK, ArenaDefinitions.TIR_REFLEXE, TIME_BOMB,
                    ArenaDefinitions.COFFRES, RAM_JAM, ArenaDefinitions.INFECTION, ZOMBIE_TAG,
                    ArenaDefinitions.COULOIR, TIME_BOMB,
                    ArenaDefinitions.TROUVE_BLOC, SPOT_THE_SNEAK,
                    ArenaDefinitions.WOOLBOW, PARTY_GAME_8BIT,
                    ArenaDefinitions.SUMO, GLITCHING_THROUGH_THE_SKY);

    /** La musique de l'épreuve {@code gameId}, s'il y en a une. */
    public static Optional<Music> forGame(String gameId) {
        return Optional.ofNullable(BY_GAME.get(gameId));
    }
}
