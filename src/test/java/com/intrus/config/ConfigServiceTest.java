package com.intrus.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.config.GameSettings.IntrusMode;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConfigServiceTest {

    private YamlConfiguration yaml;
    private AtomicInteger saves;
    private ConfigService service;

    @BeforeEach
    void setUp() {
        yaml = new YamlConfiguration();
        saves = new AtomicInteger();
        service = new ConfigService(yaml, saves::incrementAndGet);
    }

    @Test
    void emptyConfigGivesTheDocumentDefaults() {
        GameSettings s = service.settings();
        assertEquals(10, s.rounds());
        assertEquals(100, s.startScore());
        assertEquals(10, s.placementStep());
        assertEquals(20, s.goodVote());
        assertEquals(0, s.badVotePenalty());
        assertEquals(20, s.abstainPenalty());
        assertEquals(200, s.intrusLossCap());
        assertEquals(IntrusMode.FIXED, s.intrusMode());
        assertEquals(1, s.intrusCount());
        assertTrue(s.redrawEachRound());
    }

    @Test
    void setUpdatesTheSettingsAndSaves() {
        assertTrue(service.set("rounds", "5").ok());
        assertTrue(service.set("vote.good", "15").ok());
        assertTrue(service.set("intrus.mode", "RATIO").ok());
        assertTrue(service.set("intrus.ratio", "0,25").ok());
        assertTrue(service.set("intrus.redraw-each-round", "non").ok());
        GameSettings s = service.settings();
        assertEquals(5, s.rounds());
        assertEquals(15, s.goodVote());
        assertEquals(IntrusMode.RATIO, s.intrusMode());
        assertEquals(0.25, s.intrusRatio());
        assertFalse(s.redrawEachRound());
        assertEquals(5, saves.get());
    }

    @Test
    void invalidValuesAreRejectedWithoutChangingOrSaving() {
        assertFalse(service.set("rounds", "0").ok());
        assertFalse(service.set("rounds", "abc").ok());
        assertFalse(service.set("vote.good", "-5").ok());
        assertFalse(service.set("intrus.mode", "random").ok());
        assertFalse(service.set("intrus.ratio", "1.5").ok());
        assertFalse(service.set("intrus.redraw-each-round", "peut-être").ok());
        assertEquals(10, service.settings().rounds());
        assertEquals(0, saves.get());
    }

    @Test
    void ratioRejectsNanAndJavaNumberSuffixes() {
        for (String bad : new String[] {"NaN", "0.5f", "0.5d", "0x1p-1", "Infinity", "-0.5", "1e-1", ""}) {
            assertFalse(service.set("intrus.ratio", bad).ok(), bad);
        }
        assertTrue(service.set("intrus.ratio", ".5").ok());
        assertTrue(service.set("intrus.ratio", "1").ok());
        assertEquals(0, yaml.getKeys(false).stream().filter(k -> k.equals("NaN")).count());
    }

    @Test
    void missingKeyShowsTheDefaultInsteadOfNull() {
        assertEquals("10", service.get("rounds").orElseThrow());
        assertEquals("fixed", service.get("intrus.mode").orElseThrow());
        assertEquals("true", service.get("intrus.redraw-each-round").orElseThrow());
        for (String key : service.keys()) {
            assertFalse(service.get(key).orElseThrow().contains("null"), key);
        }
    }

    @Test
    void unknownKeyIsRejected() {
        assertFalse(service.set("nimporte.quoi", "1").ok());
        assertTrue(service.get("nimporte.quoi").isEmpty());
        assertEquals(0, saves.get());
    }

    @Test
    void startScoreMayBeNegative() {
        assertTrue(service.set("start-score", "-10").ok());
        assertEquals(-10, service.settings().startScore());
    }

    @Test
    void everyKeyIsReadable() {
        for (String key : service.keys()) {
            assertTrue(service.get(key).isPresent(), key);
        }
    }

    @Test
    void gamesKeyRestrictsTheWheel() {
        service.setKnownGames(() -> java.util.List.of("bon_bloc", "infection"));
        assertTrue(service.enabledGames().isEmpty());
        assertTrue(service.set("games", "Bon_Bloc, infection").ok());
        assertEquals(java.util.Set.of("bon_bloc", "infection"), service.enabledGames());
        assertFalse(service.set("games", "bon_bloc,nimporte").ok());
        assertEquals(2, service.enabledGames().size());
        assertTrue(service.set("games", "all").ok());
        assertTrue(service.enabledGames().isEmpty());
    }
}
