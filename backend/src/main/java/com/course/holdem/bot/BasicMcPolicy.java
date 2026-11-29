package com.course.holdem.bot;

import com.course.holdem.game.engine.GameEngine;
import com.course.holdem.game.engine.HandEvaluator;
import java.util.*;
import java.util.random.RandomGenerator;

/** BASIC_MC_V1 sees only public information and its own cards. No engine reference is retained. */
public final class BasicMcPolicy {
    public record Decision(String actionType, Long raiseTo, int sampleCount, Double equityEstimate,
                            long computeMs, String fallbackReason) { }
    public Decision decide(GameEngine.BotObservation observation, RandomGenerator random) {
        return decide(observation, random, 300, 1_000_000_000L);
    }

    /** Same policy with an explicit sample/time budget, used by offline experiments. */
    public Decision decide(GameEngine.BotObservation observation, RandomGenerator random,
                           int maxSamples, long budgetNanos) {
        long started = System.nanoTime();
        var unknown = new ArrayList<String>();
        for (char rank : "23456789TJQKA".toCharArray()) for (char suit : "cdhs".toCharArray()) {
            String card = "" + rank + suit;
            if (!observation.holeCards().contains(card) && !observation.board().contains(card)) unknown.add(card);
        }
        int samples = 0; double score = 0;
        while (samples < maxSamples && System.nanoTime() - started < budgetNanos && !Thread.currentThread().isInterrupted()) {
            var sample = new ArrayList<>(unknown);
            int draws = 2 + 5 - observation.board().size();
            for (int i = 0; i < draws; i++) Collections.swap(sample, i, i + random.nextInt(sample.size() - i));
            var board = new ArrayList<>(observation.board()); board.addAll(sample.subList(2, draws));
            var own = new ArrayList<>(board); own.addAll(observation.holeCards());
            var opposing = new ArrayList<>(board); opposing.addAll(sample.subList(0, 2));
            int compare = HandEvaluator.evaluate(own).compareTo(HandEvaluator.evaluate(opposing));
            score += compare > 0 ? 1 : compare == 0 ? 0.5 : 0; samples++;
        }
        long elapsed = (System.nanoTime() - started) / 1_000_000;
        var legal = observation.legalActions();
        if (samples < 30 || Thread.currentThread().isInterrupted()) {
            return new Decision(legal.types().contains("CHECK") ? "CHECK" : "FOLD", null, samples, null, elapsed,
                Thread.currentThread().isInterrupted() ? "INTERRUPTED" : "INSUFFICIENT_SAMPLES");
        }
        double equity = score / samples;
        var own = observation.players().stream().filter(p -> p.seat() == observation.seat()).findFirst().orElseThrow();
        long maxMatch = own.totalContribution() + own.stack();
        long excess = observation.players().stream().filter(p -> p.seat() != observation.seat())
            .mapToLong(p -> Math.max(0, p.totalContribution() - maxMatch)).sum();
        double potOdds = legal.callCost() == 0 ? 0 : (double) legal.callCost() / (observation.potTotal() - excess + legal.callCost());
        if (legal.callCost() > 0 && equity < potOdds + 0.03) return new Decision("FOLD", null, samples, equity, elapsed, null);
        if (equity >= 0.70) {
            long halfPot = (observation.potTotal() + 1) / 2;
            if (legal.types().contains("BET") && legal.maxRaiseTo() >= 20) return new Decision("BET",
                Math.min(legal.maxRaiseTo(), Math.max(legal.minBetTo(), halfPot)), samples, equity, elapsed, null);
            if (legal.types().contains("RAISE") && legal.maxRaiseTo() >= observation.currentBet() + observation.lastFullRaiseSize()) return new Decision("RAISE", Math.min(legal.maxRaiseTo(),
                Math.max(legal.minRaiseTo(), observation.currentBet() + Math.max(observation.lastFullRaiseSize(), halfPot))), samples, equity, elapsed, null);
            if (legal.types().contains("ALL_IN") && own.streetBet() + own.stack() > observation.currentBet()) {
                return new Decision("ALL_IN", null, samples, equity, elapsed, null);
            }
        }
        return new Decision(legal.types().contains("CHECK") ? "CHECK" : "CALL", null, samples, equity, elapsed, null);
    }
}
