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

    /** « Spot the Sneak » (3 min 13,5 s) : Le bon bloc et Les coffres de mémoire. */
    public static final Music SPOT_THE_SNEAK = new Music("dulia:music.spot_the_sneak", 3871);

    /** « Time Bomb » (3 min 0,1 s) : Tir réflexe. */
    public static final Music TIME_BOMB = new Music("dulia:music.time_bomb", 3602);

    /** « Play Me Like That Video Game » (Josef Bel Habib, 1 min 31,6 s) : Woolbow, reprise de Celestia. */
    public static final Music PARTY_GAME_8BIT = new Music("dulia:music.party_game_8bit", 1831);

    private static final Map<String, Music> BY_GAME =
            Map.of(ArenaDefinitions.BON_BLOC, SPOT_THE_SNEAK, ArenaDefinitions.TIR_REFLEXE, TIME_BOMB,
                    ArenaDefinitions.COFFRES, SPOT_THE_SNEAK, ArenaDefinitions.WOOLBOW, PARTY_GAME_8BIT);

    /** La musique de l'épreuve {@code gameId}, s'il y en a une. */
    public static Optional<Music> forGame(String gameId) {
        return Optional.ofNullable(BY_GAME.get(gameId));
    }
}
