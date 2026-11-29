package com.course.holdem.game.engine;

import java.util.*;
import java.util.function.IntPredicate;

/** Stable physical seat order, independent of display position. */
public final class SeatRing {
    private final List<Integer> seats;
    public SeatRing(Collection<Integer> seats) {
        this.seats = seats.stream().sorted().toList();
        if (this.seats.isEmpty() || new HashSet<>(this.seats).size() != this.seats.size()) {
            throw new IllegalArgumentException("Seats must be nonempty and unique");
        }
    }
    public OptionalInt nextEligible(int after, IntPredicate eligible) {
        for (int seat : seats) if (seat > after && eligible.test(seat)) return OptionalInt.of(seat);
        for (int seat : seats) if (seat <= after && eligible.test(seat)) return OptionalInt.of(seat);
        return OptionalInt.empty();
    }
}
