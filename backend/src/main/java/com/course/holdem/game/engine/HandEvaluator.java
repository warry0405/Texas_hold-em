package com.course.holdem.game.engine;

import java.util.*;

/** Exhaustively compares the 5-card subsets; suits never break a poker tie. */
public final class HandEvaluator {
    private static final String RANKS = "23456789TJQKA";
    private HandEvaluator() { }
    public record Rank(int category, List<Integer> tieBreakers, List<String> bestFive) implements Comparable<Rank> {
        public Rank { tieBreakers = List.copyOf(tieBreakers); bestFive = List.copyOf(bestFive); }
        @Override public int compareTo(Rank other) {
            int result = Integer.compare(category, other.category);
            for (int i = 0; result == 0 && i < tieBreakers.size(); i++) {
                result = Integer.compare(tieBreakers.get(i), other.tieBreakers.get(i));
            }
            return result;
        }
    }
    public static Rank evaluate(List<String> cards) {
        if (cards == null || cards.size() < 5 || cards.size() > 7
                || new HashSet<>(cards).size() != cards.size()
                || cards.stream().anyMatch(c -> c == null || !c.matches("[2-9TJQKA][cdhs]"))) {
            throw new IllegalArgumentException("Expected 5 to 7 unique standard cards");
        }
        Rank best = null;
        int n = cards.size();
        for (int a = 0; a < n - 4; a++) for (int b = a + 1; b < n - 3; b++)
            for (int c = b + 1; c < n - 2; c++) for (int d = c + 1; d < n - 1; d++)
                for (int e = d + 1; e < n; e++) {
                    Rank candidate = rankFive(List.of(cards.get(a), cards.get(b), cards.get(c), cards.get(d), cards.get(e)));
                    if (best == null || candidate.compareTo(best) > 0 || candidate.compareTo(best) == 0
                            && String.join("", candidate.bestFive()).compareTo(String.join("", best.bestFive())) < 0) {
                        best = candidate;
                    }
                }
        return best;
    }
    private static Rank rankFive(List<String> cards) {
        int[] counts = new int[15];
        for (String card : cards) counts[RANKS.indexOf(card.charAt(0)) + 2]++;
        List<Integer> descending = new ArrayList<>();
        for (int value = 14; value >= 2; value--) for (int i = 0; i < counts[value]; i++) descending.add(value);
        boolean flush = cards.stream().allMatch(c -> c.charAt(1) == cards.get(0).charAt(1));
        int straight = 0;
        for (int high = 14; high >= 5; high--) {
            boolean found = true;
            for (int v = high - 4; v <= high; v++) if (counts[v == 1 ? 14 : v] == 0) found = false;
            if (found) { straight = high; break; }
        }
        List<Integer> groups = new ArrayList<>();
        for (int v = 2; v <= 14; v++) if (counts[v] > 0) groups.add(v);
        groups.sort(Comparator.<Integer>comparingInt(v -> counts[v]).reversed().thenComparing(Comparator.reverseOrder()));
        int category; List<Integer> tie;
        if (flush && straight > 0) { category = 8; tie = List.of(straight); }
        else if (counts[groups.get(0)] == 4) { category = 7; tie = groups; }
        else if (counts[groups.get(0)] == 3 && counts[groups.get(1)] == 2) { category = 6; tie = groups; }
        else if (flush) { category = 5; tie = descending; }
        else if (straight > 0) { category = 4; tie = List.of(straight); }
        else if (counts[groups.get(0)] == 3) { category = 3; tie = groups; }
        else if (counts[groups.get(0)] == 2 && counts[groups.get(1)] == 2) { category = 2; tie = groups; }
        else if (counts[groups.get(0)] == 2) { category = 1; tie = groups; }
        else { category = 0; tie = descending; }
        return new Rank(category, tie, cards.stream().sorted().toList());
    }
}
