package com.intrus.score;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.intrus.score.VoteResolver.Reason;
import com.intrus.score.VoteResolver.Transfer;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ScoreBookTest {

    @Test
    void newPlayersStartWithTheStartScore() {
        ScoreBook<String> book = new ScoreBook<>(100);
        book.register("a");
        assertEquals(100, book.get("a"));
    }

    @Test
    void registeringAgainKeepsTheScore() {
        ScoreBook<String> book = new ScoreBook<>(100);
        book.register("a");
        book.add("a", 50);
        book.register("a");
        assertEquals(150, book.get("a"));
        assertTrue(book.has("a"));
        assertFalse(book.has("b"));
    }

    @Test
    void unknownPlayerIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ScoreBook<String>(100).get("zz"));
    }

    @Test
    void scoresCanGoNegative() {
        ScoreBook<String> book = new ScoreBook<>(100);
        book.register("intrus");
        book.add("intrus", -250);
        assertEquals(-150, book.get("intrus"));
    }

    @Test
    void transfersMoveThePointsAndLostPointsVanish() {
        ScoreBook<String> book = new ScoreBook<>(100);
        List.of("a", "b", "intrus").forEach(book::register);
        book.apply(List.of(
                new Transfer<>("intrus", "a", 20, Reason.GOOD_VOTE),
                new Transfer<String>("b", null, 20, Reason.ABSTENTION)));
        assertEquals(Map.of("a", 120, "b", 80, "intrus", 80), book.snapshot());
    }

    @Test
    void spec_example_intrusFirstWith7GoodVotesNetsPlus10() {
        ScoreBook<String> book = new ScoreBook<>(100);
        book.register("intrus");
        book.add("intrus", 150);
        for (int i = 0; i < 7; i++) {
            book.register("v" + i);
        }
        for (int i = 0; i < 7; i++) {
            book.apply(List.of(new Transfer<>("intrus", "v" + i, 20, Reason.GOOD_VOTE)));
        }
        assertEquals(110, book.get("intrus"));
    }
}
