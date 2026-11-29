package com.course.holdem.game.engine;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SeatRingTest {
    @Test void wrapsAndSkipsIneligiblePhysicalSeats() {
        var ring = new SeatRing(List.of(8, 0, 3, 5));
        assertEquals(5, ring.nextEligible(3, s -> s != 8).orElseThrow());
        assertEquals(0, ring.nextEligible(5, s -> s != 8).orElseThrow());
        assertTrue(ring.nextEligible(0, s -> false).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new SeatRing(List.of(0, 0)));
    }
}
