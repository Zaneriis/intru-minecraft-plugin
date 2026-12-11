package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.display.Sounds;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.infection.InfectionField;
import com.intrus.minigame.infection.InfectionGame;
import com.intrus.minigame.infection.InfectionRules;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InfectionGameTest {

    /** Monde simulé : note ce qu'on lui demande. */
    private static final class FakeField implements InfectionField {
        Events events;
        final List<UUID> protectedPlayers = new ArrayList<>();
        final List<UUID> infected = new ArrayList<>();
        final List<UUID> speedItems = new ArrayList<>();
        final Map<UUID, Double> speeds = new HashMap<>();
        final Set<UUID> glowing = new java.util.HashSet<>();
        int particles;
        int cleanups;

        @Override
        public void listen(Events handler) {
            events = handler;
        }

        @Override
        public void protect(Collection<UUID> players) {
            protectedPlayers.addAll(players);
        }

        @Override
        public void infect(UUID player) {
            infected.add(player);
        }

        @Override
        public void particles(UUID player) {
            particles++;
        }

        @Override
        public void giveSpeedItems(UUID intrus) {
            speedItems.add(intrus);
        }

        @Override
        public void setSpeed(UUID player, double multiplier) {
            speeds.put(player, multiplier);
        }

        @Override
        public void glow(Collection<UUID> players, boolean on) {
            if (on) {
                glowing.addAll(players);
            } else {
                glowing.removeAll(players);
            }
        }

        @Override
        public void cleanup() {
            cleanups++;
        }
    }

    private FakeEnvironment env;
    private ManualTicker ticker;
    private RecordingDisplay display;
    private FakeField field;
    private UUID alice;
    private UUID bob;
    private UUID carol;
    private UUID dave;
    private List<List<UUID>> result;
    private UUID averaged;
    private int finishes;

    @BeforeEach
    void setUp() {
        env = new FakeEnvironment();
        ticker = new ManualTicker();
        display = new RecordingDisplay();
        field = new FakeField();
        alice = env.join("Alice");
        bob = env.join("Bob");
        carol = env.join("Carol");
        dave = env.join("Dave");
    }

    private MiniGameContext context(Set<UUID> intrus, List<UUID> participants) {
        return new MiniGameContext() {
            @Override
            public List<UUID> participants() {
                return participants;
            }

            @Override
            public Set<UUID> intrus() {
                return intrus;
            }

            @Override
            public GameEnvironment environment() {
                return env;
            }

            @Override
            public Ticker ticker() {
                return ticker;
            }

            @Override
            public void finish(List<List<UUID>> rankingGroups) {
                finishes++;
                result = rankingGroups;
                averaged = null;
            }

            @Override
            public void finish(List<List<UUID>> rankingGroups, UUID zero) {
                finishes++;
                result = rankingGroups;
                averaged = zero;
            }
        };
    }

    private InfectionGame start(Set<UUID> intrus, List<UUID> participants) {
        InfectionGame game = new InfectionGame(field, display, new Random(1));
        game.start(context(intrus, participants));
        return game;
    }

    private InfectionGame startAll(Set<UUID> intrus) {
        return start(intrus, List.of(alice, bob, carol, dave));
    }

    private void drawZero() {
        ticker.advance(InfectionRules.PATIENT_ZERO_TICKS);
    }

    @Test
    void thePatientZeroIsDrawnAfterFiveSecondsAndIsNeverTheIntrus() {
        for (int seed = 0; seed < 30; seed++) {
            field = new FakeField();
            ticker = new ManualTicker();
            InfectionGame game = new InfectionGame(field, display, new Random(seed));
            game.start(context(Set.of(bob), List.of(alice, bob, carol, dave)));
            ticker.advance(InfectionRules.PATIENT_ZERO_TICKS - 1);
            assertTrue(field.infected.isEmpty(), "personne n'est infecté avant 5 s");
            ticker.advance(1);
            assertEquals(1, field.infected.size());
            assertNotEquals(bob, field.infected.get(0), "l'intrus n'est jamais patient zéro");
        }
    }

    @Test
    void theIntrusGetsHisFourItemsAndPlayersAreProtectedFromTheStart() {
        startAll(Set.of(bob));
        assertEquals(List.of(alice, bob, carol, dave), field.protectedPlayers);
        assertEquals(List.of(bob), field.speedItems);
        assertEquals(1.0, field.speeds.get(bob));
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().equals(Set.of(bob)) && a.text().contains("4 objets pour régler ta vitesse")));
        assertTrue(display.countdowns.contains("Un joueur va être infecté:" + InfectionRules.PATIENT_ZERO_TICKS));
    }

    @Test
    void anInfectedPlayerInfectsASurvivorWhoGetsATitleAndTheSoundIsHeardByAll() {
        InfectionGame game = startAll(Set.of(bob));
        drawZero();
        UUID zero = field.infected.get(0);
        UUID victim = List.of(alice, bob, carol, dave).stream().filter(id -> !id.equals(zero)).findFirst().orElseThrow();
        field.events.hit(zero, victim);
        assertEquals(List.of(zero, victim), field.infected);
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(victim)) && t.title().equals("Infecté !") && t.subtitle().equals("Par " + env.name(zero))));
        assertTrue(env.broadcasts.contains(env.name(victim) + " a été infecté par " + env.name(zero)));
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.INFECTION_CONVERT) && s.to().size() == 4));
        assertTrue(display.highlights.stream().anyMatch(h -> h.on() && h.to().equals(Set.of(victim))));
        ticker.advance(InfectionRules.PARTICLE_INTERVAL * InfectionRules.PARTICLE_BURSTS);
        assertTrue(field.particles >= InfectionRules.PARTICLE_BURSTS * 2, "des particules sur chaque infecté pendant 1 s");
        game.stop();
    }

    @Test
    void aSurvivorCannotInfectAndAnInfectedCannotBeInfectedTwice() {
        startAll(Set.of(bob));
        drawZero();
        UUID zero = field.infected.get(0);
        List<UUID> others = List.of(alice, bob, carol, dave).stream().filter(id -> !id.equals(zero)).toList();
        field.events.hit(others.get(0), others.get(1)); // un survivant ne contamine pas
        assertEquals(List.of(zero), field.infected);
        field.events.hit(zero, others.get(0));
        field.events.hit(zero, others.get(0)); // déjà infecté
        field.events.hit(others.get(0), zero);
        assertEquals(List.of(zero, others.get(0)), field.infected);
    }

    @Test
    void theInfectedGetTheSpeedBonusAndItStacksWithTheIntrusSetting() {
        startAll(Set.of(bob));
        drawZero();
        UUID zero = field.infected.get(0);
        assertEquals(1.05, field.speeds.get(zero), 1e-9);
        field.events.speedChosen(bob, 2); // lingot de fer : ×1,3
        assertEquals(1.3, field.speeds.get(bob), 1e-9);
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().equals(Set.of(bob)) && a.text().contains("Vitesse ×1,3")));
        field.events.hit(zero, bob);
        assertEquals(1.3 * 1.05, field.speeds.get(bob), 1e-9, "le bonus d'infecté s'ajoute au réglage");
    }

    @Test
    void onlyTheIntrusCanSetASpeed() {
        startAll(Set.of(bob));
        drawZero();
        UUID zero = field.infected.get(0);
        field.events.speedChosen(zero, 3);
        assertEquals(1.05, field.speeds.get(zero), 1e-9, "seul le bonus d'infecté s'applique : ce n'est pas l'intrus");
        field.events.speedChosen(bob, 9);
        assertEquals(1.0, field.speeds.get(bob));
    }

    @Test
    void theGameEndsWhenOneSurvivorIsLeftAndRanksByInfectionOrderReversed() {
        startAll(Set.of(bob));
        drawZero();
        UUID zero = field.infected.get(0);
        List<UUID> others = new ArrayList<>(List.of(alice, bob, carol, dave));
        others.remove(zero);
        field.events.hit(zero, others.get(0)); // premier infecté
        assertEquals(0, finishes);
        field.events.hit(others.get(0), others.get(1)); // deuxième infecté : il ne reste que others.get(2)
        ticker.advance(InfectionRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        // Survivant, puis infectés du dernier au premier, le patient zéro glissé au milieu.
        assertEquals(List.of(others.get(2)), result.get(0));
        assertEquals(zero, averaged);
        List<UUID> flat = result.stream().flatMap(List::stream).toList();
        assertEquals(4, flat.size());
        assertTrue(flat.indexOf(others.get(1)) < flat.indexOf(others.get(0)), "le dernier infecté fait mieux que le premier");
        assertTrue(result.stream().anyMatch(g -> g.equals(List.of(zero))));
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Survivant :") && t.subtitle().equals(env.name(others.get(2)))));
    }

    @Test
    void afterFiveMinutesTheSurvivorsShareFirstPlace() {
        startAll(Set.of(bob));
        drawZero();
        UUID zero = field.infected.get(0);
        ticker.advance(InfectionRules.MAX_TICKS - InfectionRules.PATIENT_ZERO_TICKS + InfectionRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(3, result.get(0).size());
        assertFalse(result.get(0).contains(zero));
        assertEquals(zero, averaged);
    }

    @Test
    void theSurvivorsGlowAndAHeartbeatSpeedsUpDuringTheLastThirtySeconds() {
        startAll(Set.of(bob));
        drawZero();
        UUID zero = field.infected.get(0);
        ticker.advance(InfectionRules.MAX_TICKS - InfectionRules.GLOW_TICKS - InfectionRules.PATIENT_ZERO_TICKS - 1);
        assertTrue(field.glowing.isEmpty());
        assertTrue(display.sounds.stream().noneMatch(s -> s.key().equals(Sounds.INFECTION_HEARTBEAT)));
        ticker.advance(1);
        assertEquals(3, field.glowing.size());
        assertFalse(field.glowing.contains(zero));
        long beats = display.sounds.stream().filter(s -> s.key().equals(Sounds.INFECTION_HEARTBEAT)).count();
        assertEquals(1, beats);
        ticker.advance(InfectionRules.GLOW_TICKS - 5);
        long later = display.sounds.stream().filter(s -> s.key().equals(Sounds.INFECTION_HEARTBEAT)).count();
        assertTrue(later > 15, "plus d'un battement toutes les 1,6 s en moyenne : " + later);
    }

    @Test
    void theHeartbeatIntervalShrinksFromTwoSecondsToFourTenthsOfASecond() {
        assertEquals(40, InfectionRules.heartbeatInterval(InfectionRules.GLOW_TICKS));
        assertEquals(8, InfectionRules.heartbeatInterval(0));
        assertTrue(InfectionRules.heartbeatInterval(300) < 40 && InfectionRules.heartbeatInterval(300) > 8);
    }

    @Test
    void speedLabelsAreFrenchMultipliers() {
        assertEquals("×1", InfectionRules.speedLabel(1.0));
        assertEquals("×1,1", InfectionRules.speedLabel(1.1));
        assertEquals("×1,3", InfectionRules.speedLabel(1.3));
        assertEquals("×1,5", InfectionRules.speedLabel(1.5));
    }

    @Test
    void whenThePatientZeroLeavesAndNoInfectedRemainASurvivorIsInfectedInstead() {
        startAll(Set.of(bob));
        drawZero();
        UUID zero = field.infected.get(0);
        field.events.left(zero);
        assertEquals(2, field.infected.size(), "un remplaçant est infecté d'office");
        UUID replacement = field.infected.get(1);
        assertNotEquals(bob, replacement, "jamais l'intrus");
        assertNotEquals(zero, replacement);
        assertEquals(0, finishes);
    }

    @Test
    void whenTheOnlyRemainingSurvivorsLeaveTheGameEnds() {
        startAll(Set.of(bob));
        drawZero();
        UUID zero = field.infected.get(0);
        List<UUID> others = new ArrayList<>(List.of(alice, bob, carol, dave));
        others.remove(zero);
        field.events.left(others.get(0));
        assertEquals(0, finishes);
        field.events.left(others.get(1));
        ticker.advance(InfectionRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(others.get(2)), result.get(0));
    }

    @Test
    void withNobodyToInfectTheGameStopsAtOnce() {
        start(Set.of(alice), List.of(alice));
        drawZero();
        ticker.advance(InfectionRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(alice)), result);
        assertNull(averaged);
    }

    @Test
    void stoppingCleansTheWorldAndCancelsEverythingEvenIfCalledTwice() {
        InfectionGame game = startAll(Set.of(bob));
        drawZero();
        game.stop();
        game.stop();
        assertEquals(2, field.cleanups);
        int infected = field.infected.size();
        ticker.advance(InfectionRules.MAX_TICKS);
        assertEquals(infected, field.infected.size());
        assertEquals(0, finishes, "arrêtée : plus de classement");
        field.events.hit(field.infected.get(0), alice);
        assertEquals(infected, field.infected.size());
    }

    @Test
    void stoppingAGamePreparedButNeverStartedStillCleansTheWorld() {
        InfectionGame game = new InfectionGame(field, display, new Random(1));
        game.prepare(context(Set.of(), List.of(alice, bob, carol)));
        assertEquals(List.of(alice, bob, carol), field.protectedPlayers, "protégés dès l'arrivée");
        game.stop();
        assertEquals(1, field.cleanups);
    }
}
