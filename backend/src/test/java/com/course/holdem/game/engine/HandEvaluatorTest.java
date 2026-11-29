package com.course.holdem.game.engine;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class HandEvaluatorTest {
    static List<String> cards(String s) { return List.of(s.split(" ")); }
    @Test void ranksNineCategoriesWithoutSuitTieBreaks() {
        String[] hands = {"As Jd 9c 5h 3s", "As Ad 9c 5h 3s", "As Ad 9c 9h 3s",
            "As Ad Ac 5h 3s", "As 2d 3c 4h 5s", "As Js 9s 5s 3s", "As Ad Ac 5h 5s",
            "As Ad Ac Ah 3s", "As Ks Qs Js Ts"};
        HandEvaluator.Rank previous = null;
        for (int category = 0; category < hands.length; category++) {
            var rank = HandEvaluator.evaluate(cards(hands[category]));
            assertEquals(category, rank.category());
            if (previous != null) assertTrue(rank.compareTo(previous) > 0);
            previous = rank;
        }
        assertEquals(0, HandEvaluator.evaluate(cards("As Ad 9c 5h 3s"))
            .compareTo(HandEvaluator.evaluate(cards("Ac Ah 9d 5s 3h"))));
    }
    @Test void wheelHighAceBoardOnlyAndDoubleTrips() {
        assertEquals(List.of(5), HandEvaluator.evaluate(cards("As 2d 3c 4h 5s Kh Qc")).tieBreakers());
        assertEquals(List.of(14), HandEvaluator.evaluate(cards("As Kd Qc Jh Ts 2h 3c")).tieBreakers());
        assertEquals(0, HandEvaluator.evaluate(cards("As Ks Qs Js Ts 2h 3c"))
            .compareTo(HandEvaluator.evaluate(cards("As Ks Qs Js Ts 9h 9c"))));
        assertEquals(List.of(14, 13), HandEvaluator.evaluate(cards("As Ad Ac Kh Ks Kd 2c")).tieBreakers());
        assertThrows(IllegalArgumentException.class, () -> HandEvaluator.evaluate(cards("As As Ac Kh Ks")));
    }
}
