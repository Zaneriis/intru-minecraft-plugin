package com.intrus.display;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.arena.ArenaDefinitions;
import org.junit.jupiter.api.Test;

class MusicsTest {

    @Test
    void tirReflexePlaysTimeBombAndLoopsAtItsDuration() {
        Musics.Music music = Musics.forGame(ArenaDefinitions.TIR_REFLEXE).orElseThrow();
        assertEquals("dulia:music.time_bomb", music.key());
        assertEquals(3602, music.durationTicks());
    }

    @Test
    void bonBlocKeepsSpotTheSneakAndOtherGamesHaveNoMusic() {
        assertEquals(Musics.SPOT_THE_SNEAK, Musics.forGame(ArenaDefinitions.BON_BLOC).orElseThrow());
        assertTrue(Musics.forGame("test-a").isEmpty());
    }
}
