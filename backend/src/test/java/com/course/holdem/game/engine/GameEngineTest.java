package com.course.holdem.game.engine;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class GameEngineTest {
    static final List<GameEngine.PlayerSpec> PLAYERS = List.of(
        new GameEngine.PlayerSpec(0, "Alice", false), new GameEngine.PlayerSpec(1, "Computer", true));
    static GameEngine engine(long seed) { return new GameEngine(PLAYERS, new Random(seed)); }
    @Test void smallBlindCallStillLetsBigBlindActAndIllegalActionsAreAtomic() {
        var engine = engine(1); engine.startMatch(0);
        var before = engine.state();
        assertThrows(IllegalArgumentException.class, () -> engine.act(0, "CHECK", null, "HUMAN"));
        assertEquals(before, engine.state());
        assertThrows(IllegalArgumentException.class, () -> engine.act(0, "RAISE", 30L, "HUMAN"));
        assertEquals(before, engine.state());
        engine.act(0, "CALL", null, "HUMAN");
        assertEquals("PREFLOP", engine.state().street());
        assertEquals(1, engine.state().actorSeat());
        assertTrue(engine.legalActions(1).types().contains("CHECK"));
        engine.act(1, "CHECK", null, "BOT");
        assertEquals("FLOP", engine.state().street());
        assertEquals(1, engine.state().actorSeat());
        assertEquals(3, engine.state().board().size());
    }
    @Test void foldingRefundsUnmatchedBlindAndNextHandRotates() {
        var engine = engine(2); engine.startMatch(0); engine.act(0, "FOLD", null, "HUMAN");
        var result = engine.state().result();
        assertEquals("FOLD", result.endReason());
        assertTrue(result.revealedHoles().isEmpty());
        assertEquals(20, result.pots().get(0).amount());
        assertEquals(10, result.seatResults().stream().filter(s -> s.seat() == 1).findFirst().orElseThrow().returned());
        assertEquals(0, engine.state().potTotal());
        engine.nextHand();
        assertEquals(1, engine.state().buttonSeat());
        assertEquals(2, engine.state().handNo());
        assertConserved(engine, 2000);
    }
    @Test void shortBlindsAutomaticallyRunOutAndReturnExcess() {
        for (var stacks : List.of(Map.of(0, 7L, 1, 1000L), Map.of(0, 1000L, 1, 7L))) {
            var engine = new GameEngine(PLAYERS, new Random(4), stacks); engine.startMatch(0);
            assertNotEquals("IN_HAND", engine.state().phase());
            assertEquals(5, engine.state().board().size());
            assertEquals(14, engine.state().result().pots().get(0).amount());
            assertEquals(2, engine.state().result().revealedHoles().size());
            assertConserved(engine, 1007);
        }
    }
    @Test void allInCallRefundsExcessAndEndsMatchWhenBusted() {
        var engine = new GameEngine(PLAYERS, new Random(8), Map.of(0, 100L, 1, 300L));
        engine.startMatch(0); engine.act(0, "ALL_IN", null, "HUMAN");
        assertFalse(engine.legalActions(1).types().contains("RAISE"));
        assertFalse(engine.legalActions(1).types().contains("ALL_IN"));
        engine.act(1, "CALL", null, "BOT");
        assertEquals(200, engine.state().result().pots().get(0).amount());
        assertConserved(engine, 400);
    }
    @Test void matchBustingUsesContractEndReason() {
        var engine = engine(8); engine.startMatch(0);
        engine.act(0, "ALL_IN", null, "HUMAN"); engine.act(1, "CALL", null, "BOT");
        assertEquals("MATCH_RESULT", engine.state().phase());
        assertEquals("BUST", engine.state().matchEndReason());
        assertEquals(1, engine.state().matchWinnerSeats().size());
        assertThrows(IllegalArgumentException.class, engine::nextHand);
    }
    @Test void commonBoardFullHouseSplitsPotWithoutSuitPriority() {
        Random identityShuffle = new Random() { @Override public int nextInt(int bound) { return bound - 1; } };
        var engine = new GameEngine(PLAYERS, identityShuffle); engine.startMatch(0);
        while (engine.state().phase().equals("IN_HAND")) {
            int seat = engine.state().actorSeat();
            engine.act(seat, engine.legalActions(seat).types().contains("CHECK") ? "CHECK" : "CALL", null, "HUMAN");
        }
        var pot = engine.state().result().pots().get(0);
        assertEquals(List.of("3d", "3h", "3s", "4d", "4s"), engine.state().board());
        assertEquals(List.of(0, 1), pot.winnerSeats());
        assertEquals(List.of(20L, 20L), pot.awards().stream().map(GameEngine.PotAward::amount).toList());
        assertEquals(List.of(1000L, 1000L), engine.state().players().stream().map(GameEngine.PlayerView::stack).toList());
    }
    @Test void shortBigBlindFifteenNeedsOnlyFiveToMatch() {
        var engine = new GameEngine(PLAYERS, new Random(4), Map.of(0, 1000L, 1, 15L)); engine.startMatch(0);
        assertEquals(5, engine.legalActions(0).callCost());
        assertEquals(List.of("FOLD", "CALL"), engine.legalActions(0).types());
        engine.act(0, "CALL", null, "HUMAN");
        assertEquals(30, engine.state().result().pots().get(0).amount());
        assertConserved(engine, 1015);
    }
    @Test void postflopBetRaiseAndUndersizedAllInKeepMinimumRaise() {
        var engine = new GameEngine(PLAYERS, new Random(4), Map.of(0, 1000L, 1, 55L)); engine.startMatch(0);
        engine.act(0, "CALL", null, "HUMAN"); engine.act(1, "CHECK", null, "HUMAN");
        assertEquals(20, engine.legalActions(1).minBetTo());
        engine.act(1, "BET", 20L, "BOT");
        assertEquals(40, engine.legalActions(0).minRaiseTo());
        engine.act(0, "RAISE", 40L, "HUMAN");
        engine.act(1, "CALL", null, "BOT");
        assertEquals(110, engine.state().result().pots().get(0).amount());
        assertEquals(5, engine.state().result().seatResults().get(0).returned());
        assertConserved(engine, 1055);
    }
    @Test void shortBetCanUseAllRemainingChipsAndKeepsFullRaiseSize() {
        var engine = new GameEngine(PLAYERS, new Random(4), Map.of(0, 1000L, 1, 35L)); engine.startMatch(0);
        engine.act(0, "CALL", null, "HUMAN"); engine.act(1, "CHECK", null, "BOT");
        assertEquals(15, engine.legalActions(1).minBetTo());
        engine.act(1, "BET", 15L, "BOT");
        assertEquals(15, engine.state().currentBet());
        assertEquals(20, engine.state().lastFullRaiseSize());
        assertEquals(List.of("FOLD", "CALL"), engine.legalActions(0).types());
        engine.act(0, "CALL", null, "HUMAN");
        assertEquals(70, engine.state().result().pots().get(0).amount());
    }
    @Test void undersizedRaiseRequiresEveryRemainingChipAndDoesNotChangeFullRaiseSize() {
        var engine = new GameEngine(PLAYERS, new Random(4), Map.of(0, 1000L, 1, 55L)); engine.startMatch(0);
        engine.act(0, "CALL", null, "HUMAN"); engine.act(1, "CHECK", null, "BOT");
        engine.act(1, "CHECK", null, "BOT"); engine.act(0, "BET", 20L, "HUMAN");
        assertEquals(35, engine.legalActions(1).minRaiseTo());
        var before = engine.state();
        assertThrows(IllegalArgumentException.class, () -> engine.act(1, "RAISE", 30L, "BOT"));
        assertEquals(before, engine.state());
        engine.act(1, "RAISE", 35L, "BOT");
        assertEquals(20, engine.state().lastFullRaiseSize());
        engine.act(0, "CALL", null, "HUMAN");
        assertEquals(110, engine.state().result().pots().get(0).amount());
    }
    @Test void surrenderCompletesRealHandThenEndsMatchAndIsImmutable() {
        var engine = engine(6); engine.startMatch(0); engine.surrender(0);
        assertEquals("MATCH_RESULT", engine.state().phase());
        assertEquals("SURRENDER", engine.state().matchEndReason());
        assertEquals(List.of(1), engine.state().matchWinnerSeats());
        assertEquals("SURRENDER_AUTO", engine.state().actions().get(0).source());
        assertThrows(UnsupportedOperationException.class, () -> engine.state().players().clear());
        assertThrows(UnsupportedOperationException.class, () -> engine.state().players().get(0).holeCards().clear());
    }
    @Test void thousandRandomLegalHandsKeepChipsAndCardsValid() {
        var random = new Random(173); GameEngine engine = engine(173); engine.startMatch(0);
        for (int hand = 0; hand < 1000; hand++) {
            int guard = 0;
            while (engine.state().phase().equals("IN_HAND")) {
                assertConserved(engine, 2000);
                assertUniqueCards(engine);
                assertTrue(++guard < 100, "hand must finish");
                int seat = engine.state().actorSeat(); var legal = engine.legalActions(seat);
                String action = legal.types().get(random.nextInt(legal.types().size()));
                Long target = action.equals("BET") ? legal.minBetTo() : action.equals("RAISE") ? legal.minRaiseTo() : null;
                engine.act(seat, action, target, "HUMAN");
            }
            assertConserved(engine, 2000); assertUniqueCards(engine);
            if (engine.state().phase().equals("MATCH_RESULT")) { engine = engine(random.nextLong()); engine.startMatch(0); }
            else engine.nextHand();
        }
    }
    static void assertConserved(GameEngine engine, long expected) {
        var state = engine.state();
        assertEquals(expected, state.players().stream().mapToLong(GameEngine.PlayerView::stack).sum() + state.potTotal());
        assertEquals(state.potTotal(), state.players().stream().mapToLong(GameEngine.PlayerView::totalContribution).sum());
        assertTrue(state.players().stream().allMatch(p -> p.stack() >= 0));
    }
    static void assertUniqueCards(GameEngine engine) {
        var cards = new ArrayList<>(engine.state().board()); engine.state().players().forEach(p -> cards.addAll(p.holeCards()));
        assertEquals(cards.size(), new HashSet<>(cards).size());
    }
}
