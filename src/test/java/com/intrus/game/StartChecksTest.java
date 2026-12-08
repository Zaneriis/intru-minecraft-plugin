package com.intrus.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class StartChecksTest {

    @Test
    void validPartyHasNoBlockerNorWarning() {
        StartChecks.Report r = StartChecks.check(8, 3, 15, true, List.of(), List.of());
        assertTrue(r.blockers().isEmpty());
        assertTrue(r.canStart(false));
    }

    @Test
    void tooFewOrTooManyPlayersBlock() {
        assertEquals(1, StartChecks.check(2, 3, 15, false, List.of(), List.of()).blockers().size());
        assertEquals(1, StartChecks.check(16, 3, 15, false, List.of(), List.of()).blockers().size());
        assertTrue(StartChecks.check(3, 3, 15, false, List.of(), List.of()).canStart(false));
        assertTrue(StartChecks.check(15, 3, 15, false, List.of(), List.of()).canStart(false));
    }

    @Test
    void missingPackBlocksOnlyWhenRequired() {
        assertTrue(StartChecks.check(5, 3, 15, false, List.of("Bob"), List.of()).canStart(false));
        StartChecks.Report r = StartChecks.check(5, 3, 15, true, List.of("Bob", "Carol"), List.of());
        assertFalse(r.canStart(false));
        assertTrue(r.blockers().get(0).contains("Bob, Carol"));
    }

    @Test
    void forceOverridesWarningsButNeverBlockers() {
        StartChecks.Report warned = new StartChecks.Report(List.of(), List.of("une épreuve est incomplète"));
        assertFalse(warned.canStart(false));
        assertTrue(warned.canStart(true));
        StartChecks.Report blocked = new StartChecks.Report(List.of("trop peu"), List.of());
        assertFalse(blocked.canStart(true));
    }

    @Test
    void unknownPackStateIsAWarningNotABlocker() {
        StartChecks.Report r = StartChecks.check(5, 3, 15, true, List.of(), List.of("Bob"));
        assertTrue(r.blockers().isEmpty());
        assertEquals(1, r.warnings().size());
        assertTrue(r.warnings().get(0).contains("Bob"));
        assertFalse(r.canStart(false));
        assertTrue(r.canStart(true));
        // Sans pack exigé, l'état inconnu ne gêne pas.
        assertTrue(StartChecks.check(5, 3, 15, false, List.of(), List.of("Bob")).canStart(false));
    }
}
