package com.course.holdem.bot;

import com.course.holdem.game.engine.GameEngine;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class BasicMcPolicyTest {
    @Test void strongHandUsesExplicitAllInWhenOrdinaryBetMinimumIsUnavailable() {
        var observation = new GameEngine.BotObservation(1, List.of("As", "Ks"), List.of("Qs", "Js", "Ts"),
            "FLOP", 0, 40, 0, 20, List.of(new GameEngine.PublicPlayer(0, 980, 0, 20, false, false),
                new GameEngine.PublicPlayer(1, 15, 0, 20, false, false)), List.of(),
            new GameEngine.LegalActions(List.of("FOLD", "CHECK", "BET", "ALL_IN"), 0, 15L, null, 15L));
        var decision = new BasicMcPolicy().decide(observation, new Random(12));
        assertEquals("ALL_IN", decision.actionType());
        assertNull(decision.raiseTo());
        assertEquals(1.0, decision.equityEstimate());
    }
    @Test void changingActualOpponentAndFutureDeckDoesNotChangeFixedObservationDecision() {
        var specs = List.of(new GameEngine.PlayerSpec(0, "Human", false), new GameEngine.PlayerSpec(1, "Bot", true));
        Random identity = new Random() { @Override public int nextInt(int bound) { return bound - 1; } };
        Random changedHidden = new Random() { @Override public int nextInt(int bound) { return bound == 52 ? 0 : bound - 1; } };
        var first = new GameEngine(specs, identity); first.startMatch(1);
        var second = new GameEngine(specs, changedHidden); second.startMatch(1);
        assertNotEquals(first.state().players().get(0).holeCards(), second.state().players().get(0).holeCards());
        assertEquals(first.observation(1), second.observation(1));
        var before = first.state();
        var policy = new BasicMcPolicy();
        var decision = policy.decide(first.observation(1), new Random(99));
        var other = policy.decide(second.observation(1), new Random(99));
        assertEquals(decision.actionType(), other.actionType());
        assertEquals(decision.raiseTo(), other.raiseTo());
        assertEquals(decision.equityEstimate(), other.equityEstimate());
        assertEquals(before, first.state(), "sampling must never mutate the real deck or engine");
    }
    @Test void observationHasOnlyOwnCardsAndDecisionsStayLegal() {
        var engine = new GameEngine(List.of(new GameEngine.PlayerSpec(0,"A",false),
            new GameEngine.PlayerSpec(1,"B",true)), new Random(4)); engine.startMatch(1);
        var observation = engine.observation(1);
        assertEquals(2, observation.holeCards().size());
        assertEquals(2, observation.players().size());
        assertTrue(Arrays.stream(GameEngine.PublicPlayer.class.getRecordComponents())
            .noneMatch(c -> c.getName().equals("holeCards")));
        var policy = new BasicMcPolicy();
        var decision = policy.decide(observation, new Random(5));
        assertTrue(observation.legalActions().types().contains(decision.actionType()));
        assertTrue(decision.sampleCount() >= 30 && decision.sampleCount() <= 300);
        assertNotNull(decision.equityEstimate());
        var again = policy.decide(observation, new Random(5));
        assertEquals(decision.actionType(), again.actionType());
        assertEquals(decision.equityEstimate(), again.equityEstimate());
        engine.act(1, decision.actionType(), decision.raiseTo(), "BOT");
    }
    @Test void interruptedWorkReturnsConservativeFallbackWithoutFakeEquity() {
        var engine = new GameEngine(List.of(new GameEngine.PlayerSpec(0,"A",false),
            new GameEngine.PlayerSpec(1,"B",true)), new Random(4)); engine.startMatch(1);
        Thread.currentThread().interrupt();
        try {
            var decision = new BasicMcPolicy().decide(engine.observation(1), new Random(6));
            assertEquals("FOLD", decision.actionType()); assertNull(decision.equityEstimate());
            assertEquals(0, decision.sampleCount()); assertNotNull(decision.fallbackReason());
        } finally { Thread.interrupted(); }
    }
}
