package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.display.Sounds;
import com.intrus.minigame.MiniGameContext;
import com.intrus.minigame.sumo.SumoField;
import com.intrus.minigame.sumo.SumoGame;
import com.intrus.minigame.sumo.SumoRules;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SumoGameTest {

    private record Knock(UUID attacker, UUID victim, double strength) {}

    /** Monde simulé : note ce qu'on lui demande et fait tomber qui on veut. */
    private static final class FakeField implements SumoField {
        Events events;
        boolean platform = true;
        int shrinksLeft = 3;
        final List<UUID> protectedPlayers = new ArrayList<>();
        final List<UUID> heavyGiven = new ArrayList<>();
        final List<String> heavyChanges = new ArrayList<>();
        final List<Knock> knocks = new ArrayList<>();
        final List<String> shrinkLog = new ArrayList<>();
        final Set<UUID> toDrop = new HashSet<>();
        final List<UUID> spectated = new ArrayList<>();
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
        public boolean capture() {
            return platform;
        }

        @Override
        public void giveHeavyFeet(UUID intrus) {
            heavyGiven.add(intrus);
        }

        @Override
        public void setHeavyFeet(UUID player, boolean on) {
            heavyChanges.add(player + ":" + on);
        }

        @Override
        public void knock(UUID attacker, UUID victim, double strength) {
            knocks.add(new Knock(attacker, victim, strength));
        }

        @Override
        public boolean hasNextShrink() {
            return shrinksLeft > 0;
        }

        @Override
        public int nextShrink() {
            if (shrinksLeft == 0) {
                shrinkLog.add("fini");
                return 0;
            }
            shrinksLeft--;
            shrinkLog.add("annonce");
            return 10;
        }

        @Override
        public void blink(boolean red) {
            shrinkLog.add(red ? "rouge" : "normal");
        }

        @Override
        public void removeShrink() {
            shrinkLog.add("retrait");
        }

        @Override
        public Set<UUID> fallen(Collection<UUID> alive) {
            Set<UUID> out = new HashSet<>(toDrop);
            out.retainAll(alive);
            return out;
        }

        @Override
        public void spectate(UUID player) {
            spectated.add(player);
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
            }
        };
    }

    private SumoGame startAll(Set<UUID> intrus) {
        SumoGame game = new SumoGame(field, display);
        game.start(context(intrus, List.of(alice, bob, carol, dave)));
        return game;
    }

    private void drop(UUID... ids) {
        field.toDrop.addAll(List.of(ids));
        ticker.advance(SumoRules.POLL_TICKS);
    }

    @Test
    void theIntrusGetsHisItemWithThePowerOffAndPlayersAreProtected() {
        startAll(Set.of(bob));
        assertEquals(List.of(alice, bob, carol, dave), field.protectedPlayers);
        assertEquals(List.of(bob), field.heavyGiven);
        assertTrue(field.heavyChanges.isEmpty(), "le pouvoir est coupé au départ");
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().equals(Set.of(bob)) && a.text().equals("Clic droit : reculer 40 % moins loin")));
    }

    @Test
    void aHitKnocksTheVictimBackWithTheBaseStrengthAndShowsThePunchBar() {
        startAll(Set.of(bob));
        field.events.hit(alice, carol);
        assertEquals(List.of(new Knock(alice, carol, SumoRules.BASE_KNOCKBACK)), field.knocks);
        assertTrue(display.actionBars.stream().anyMatch(a -> a.to().equals(Set.of(alice)) && a.text().equals("+0,00 | 4%")));
    }

    @Test
    void aVictimCannotBeKnockedAgainDuringHalfASecond() {
        startAll(Set.of());
        field.events.hit(alice, carol);
        field.events.hit(bob, carol);
        field.events.hit(alice, carol);
        assertEquals(1, field.knocks.size());
        ticker.advance(SumoRules.HIT_IMMUNITY_TICKS);
        field.events.hit(bob, carol);
        assertEquals(2, field.knocks.size());
    }

    @Test
    void theKnockbackGrowsEvery25PunchesAndTheAttackerHearsIt() {
        startAll(Set.of());
        for (int i = 0; i < SumoRules.EXTRA_KNOCKBACK_EACH_PUNCHES; i++) {
            field.events.hit(alice, carol);
            ticker.advance(SumoRules.HIT_IMMUNITY_TICKS);
        }
        assertEquals(SumoRules.BASE_KNOCKBACK, field.knocks.get(0).strength(), 1e-9);
        assertEquals(SumoRules.BASE_KNOCKBACK + SumoRules.EXTRA_KNOCKBACK_BONUS, field.knocks.get(24).strength(), 1e-9);
        assertEquals(1, display.sounds.stream().filter(s -> s.key().equals(Sounds.SUMO_LEVEL_UP)).count());
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.SUMO_LEVEL_UP) && s.to().equals(Set.of(alice))));
    }

    @Test
    void heavyFeetReduceTheKnockbackOfTheIntrusOnlyWhileActive() {
        startAll(Set.of(bob));
        field.events.hit(alice, bob);
        assertEquals(0.4, field.knocks.get(0).strength(), 1e-9, "pouvoir coupé : recul normal");
        ticker.advance(SumoRules.HIT_IMMUNITY_TICKS);
        field.events.toggle(bob);
        assertEquals(List.of(bob + ":true"), field.heavyChanges);
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.READY_ON) && s.to().equals(Set.of(bob))));
        field.events.hit(alice, bob);
        assertEquals(0.4 * 0.6, field.knocks.get(1).strength(), 1e-9);
        field.events.hit(alice, carol);
        assertEquals(0.4, field.knocks.get(2).strength(), 1e-9, "les autres reculent normalement");
        ticker.advance(SumoRules.TOGGLE_COOLDOWN_TICKS);
        field.events.toggle(bob);
        assertEquals(List.of(bob + ":true", bob + ":false"), field.heavyChanges);
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.READY_OFF)));
    }

    @Test
    void theToggleHasACooldownAndOnlyTheIntrusCanUseIt() {
        startAll(Set.of(bob));
        field.events.toggle(alice);
        assertTrue(field.heavyChanges.isEmpty(), "ce n'est pas l'intrus");
        field.events.toggle(bob);
        field.events.toggle(bob);
        assertEquals(1, field.heavyChanges.size(), "double clic ignoré");
    }

    @Test
    void thePlatformBlinksThenShrinksEvery20SecondsUntilNothingIsLeft() {
        startAll(Set.of());
        assertTrue(display.countdowns.contains("Réduction de la plateforme:" + SumoRules.SHRINK_INTERVAL_TICKS));
        ticker.advance(SumoRules.SHRINK_INTERVAL_TICKS - 1);
        assertTrue(field.shrinkLog.isEmpty(), "rien avant 20 s");
        ticker.advance(1);
        assertEquals("annonce", field.shrinkLog.get(0));
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.SUMO_SHRINK) && s.to().size() == 4),
                "l'annonce de la réduction est entendue de tous");
        assertEquals("rouge", field.shrinkLog.get(1));
        ticker.advance(SumoRules.BLINK_TICKS);
        assertTrue(field.shrinkLog.contains("normal"), "le clignotement alterne");
        assertEquals("retrait", field.shrinkLog.get(field.shrinkLog.size() - 1), "la couche disparaît après 3 s");
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.BONBLOC_POP)));
        // Les deux couches suivantes, puis plus rien à retirer : le compte à rebours ne repart plus.
        ticker.advance(SumoRules.SHRINK_INTERVAL_TICKS + SumoRules.BLINK_TICKS);
        ticker.advance(SumoRules.SHRINK_INTERVAL_TICKS + SumoRules.BLINK_TICKS);
        display.countdowns.clear();
        ticker.advance(SumoRules.SHRINK_INTERVAL_TICKS * 2);
        assertEquals(3, field.shrinkLog.stream().filter("retrait"::equals).count());
        assertEquals("retrait", field.shrinkLog.get(field.shrinkLog.size() - 1), "plus rien à annoncer ni à retirer");
        assertTrue(display.countdowns.isEmpty(), "plus de compte à rebours quand il ne reste aucune couche");
    }

    @Test
    void noCountdownIsShownWhenThePlatformCannotShrink() {
        field.shrinksLeft = 0;
        startAll(Set.of());
        assertTrue(display.countdowns.isEmpty());
        ticker.advance(SumoRules.SHRINK_INTERVAL_TICKS * 2);
        assertTrue(field.shrinkLog.isEmpty());
    }

    @Test
    void playersWhoFallInTheSameCheckAreTiedAndTheLastOneStandingWins() {
        startAll(Set.of(bob));
        drop(alice);
        assertTrue(env.spectatorMode.contains(alice));
        assertEquals(List.of(alice), field.spectated);
        assertTrue(display.titles.stream().anyMatch(t -> t.to().equals(Set.of(alice)) && t.title().equals("Éliminé")));
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.SUMO_KILL) && s.to().size() == 4),
                "le son d'élimination est entendu de tous");
        assertTrue(env.broadcasts.contains("Alice est tombé"));
        assertEquals(0, finishes);
        drop(bob, carol); // deux chutes au même tick : ex æquo, Dave gagne
        ticker.advance(SumoRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(3, result.size());
        assertEquals(List.of(dave), result.get(0));
        assertEquals(Set.of(bob, carol), new HashSet<>(result.get(1)));
        assertEquals(List.of(alice), result.get(2));
        assertTrue(display.titles.stream().anyMatch(t -> t.title().equals("Survivant :") && t.subtitle().equals("Dave")));
        assertTrue(display.sounds.stream().anyMatch(s -> s.key().equals(Sounds.END_SFX)));
    }

    @Test
    void ifTheLastPlayersFallTogetherTheyShareFirstPlace() {
        startAll(Set.of());
        drop(alice);
        drop(bob, carol, dave);
        ticker.advance(SumoRules.END_TITLE_TICKS);
        assertEquals(2, result.size());
        assertEquals(Set.of(bob, carol, dave), new HashSet<>(result.get(0)));
        assertEquals(List.of(alice), result.get(1));
    }

    @Test
    void aDisconnectedPlayerIsEliminated() {
        startAll(Set.of());
        field.events.left(alice);
        field.events.left(bob);
        assertEquals(0, finishes);
        field.events.left(carol);
        ticker.advance(SumoRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(dave), result.get(0));
        field.events.left(dave); // épreuve terminée : sans effet
        assertEquals(1, finishes);
    }

    @Test
    void whenTimeRunsOutTheSurvivorsAreTied() {
        startAll(Set.of());
        drop(alice);
        ticker.advance(SumoRules.MAX_TICKS);
        ticker.advance(SumoRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(Set.of(bob, carol, dave), new HashSet<>(result.get(0)));
        assertEquals(List.of(alice), result.get(1));
    }

    @Test
    void aSoloPlayerKeepsPlayingUntilHeFalls() {
        SumoGame game = new SumoGame(field, display);
        game.start(context(Set.of(), List.of(alice)));
        ticker.advance(100);
        assertEquals(0, finishes);
        drop(alice);
        ticker.advance(SumoRules.END_TITLE_TICKS);
        assertEquals(1, finishes);
        assertEquals(List.of(List.of(alice)), result);
    }

    @Test
    void withoutAPlatformTheRoundIsCancelledAndEveryoneIsTied() {
        field.platform = false;
        startAll(Set.of(bob));
        ticker.advance(1);
        assertEquals(1, finishes);
        assertEquals(1, result.size());
        assertEquals(4, result.get(0).size());
        assertTrue(env.said("plateforme introuvable"));
        assertTrue(field.heavyGiven.isEmpty());
    }

    @Test
    void prepareProtectsAndCapturesBeforeTheStartAndStopCleansUp() {
        SumoGame game = new SumoGame(field, display);
        MiniGameContext ctx = context(Set.of(bob), List.of(alice, bob, carol, dave));
        game.prepare(ctx);
        assertEquals(4, field.protectedPlayers.size());
        game.stop(); // arrêt avant le départ : rien ne plante, le monde est nettoyé
        assertEquals(1, field.cleanups);
        game.stop();
        assertEquals(2, field.cleanups, "stop est idempotent côté épreuve");
        assertEquals(0, finishes);
    }

    @Test
    void stopCancelsEverythingAndGivesBackThePlayersWhoWatched() {
        SumoGame game = startAll(Set.of(bob));
        drop(alice);
        game.stop();
        assertEquals(1, field.cleanups);
        assertFalse(env.spectatorMode.contains(alice), "le spectateur retrouve son mode");
        ticker.advance(SumoRules.MAX_TICKS);
        assertEquals(0, finishes, "plus rien ne s'exécute après stop");
        assertTrue(field.shrinkLog.isEmpty(), "plus de réduction après stop");
    }
}
