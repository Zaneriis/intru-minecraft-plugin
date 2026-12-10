package com.intrus.display;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.display.WheelAnimation.Frame;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class WheelAnimationTest {

    private static final List<String> TEN =
            List.of("infection", "woolbow", "escalier", "chrono", "bon_bloc", "couloir", "tir_reflexe", "coffres",
                    "trouve_bloc", "sumo");

    @Test
    void theWheelAlwaysStopsOnTheTargetInTheCenter() {
        for (String target : TEN) {
            for (int seed = 0; seed < 20; seed++) {
                List<Frame> frames = WheelAnimation.frames(TEN, target, new Random(seed));
                assertEquals(target, frames.get(frames.size() - 1).center(), target + " seed " + seed);
            }
        }
    }

    @Test
    void eachShiftMovesTheImagesOneCaseToTheLeft() {
        List<Frame> frames = WheelAnimation.frames(TEN, "sumo", new Random(3));
        for (int i = 0; i + 1 < frames.size(); i++) {
            assertEquals(frames.get(i).center(), frames.get(i + 1).left());
            assertEquals(frames.get(i).right(), frames.get(i + 1).center());
        }
    }

    @Test
    void itStartsFastThenSlowsDownAndLastsAboutFourSecondsWithThePause() {
        List<Frame> frames = WheelAnimation.frames(TEN, "chrono", new Random(1));
        assertEquals(0, frames.get(0).delay());
        long previous = -1;
        long previousInterval = 0;
        for (Frame f : frames) {
            if (previous >= 0) {
                long interval = f.delay() - previous;
                assertTrue(interval >= previousInterval, "l'écart ne doit jamais diminuer");
                previousInterval = interval;
            }
            previous = f.delay();
        }
        assertEquals(2, frames.get(1).delay() - frames.get(0).delay());
        assertEquals(12, frames.get(frames.size() - 1).delay() - frames.get(frames.size() - 2).delay());
        // 1 s de décalages rapides (10 × 2 ticks), puis 4 + 6 + 8 + 12 : 50 ticks, plus 30 ticks de pause.
        assertEquals(50, WheelAnimation.duration(frames));
        assertEquals(80, WheelAnimation.duration(frames) + WheelAnimation.HOLD_TICKS);
    }

    @Test
    void worksWithFewGamesAndAddsAMissingTarget() {
        List<Frame> one = WheelAnimation.frames(List.of("a"), "a", new Random(1));
        assertEquals("a", one.get(one.size() - 1).center());
        List<Frame> two = WheelAnimation.frames(List.of("a", "b"), "b", new Random(1));
        assertEquals("b", two.get(two.size() - 1).center());
        List<Frame> missing = WheelAnimation.frames(List.of("a", "b"), "c", new Random(1));
        assertEquals("c", missing.get(missing.size() - 1).center());
    }

    @Test
    void glyphsExistForTheTenGamesOnly() {
        TEN.forEach(id -> assertTrue(Glyphs.wheel(id).isPresent(), id));
        assertTrue(Glyphs.wheel("test-a").isEmpty());
        assertEquals("", Glyphs.wheel("woolbow").orElseThrow());
    }

    @Test
    void eachWheelImageStaysDisplayedUntilTheNextOne() {
        int maxGap = java.util.Arrays.stream(WheelAnimation.INTERVALS).max().orElseThrow();
        assertTrue(BukkitDisplay.WHEEL_STAY_TICKS >= maxGap,
                "sinon la roue disparaît entre deux images et clignote");
    }
}
