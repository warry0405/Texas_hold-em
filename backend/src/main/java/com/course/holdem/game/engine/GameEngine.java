package com.course.holdem.game.engine;

import java.util.*;
import java.util.random.RandomGenerator;

/** Single-room serial domain core. Only the server projector may consume State. */
public final class GameEngine {
    public record PlayerSpec(int seat, String nickname, boolean bot) { }
    public record PlayerView(int seat, String nickname, boolean bot, long stack, long streetBet,
                             long totalContribution, boolean folded, boolean allIn, List<String> holeCards) {
        public PlayerView { holeCards = List.copyOf(holeCards); }
    }
    public record ActionLog(int seq, int seat, String street, String actionType, Long raiseTo,
                            long chipsPaid, String source) { }
    public record LegalActions(List<String> types, long callCost, Long minBetTo, Long minRaiseTo, Long maxRaiseTo) {
        public LegalActions { types = List.copyOf(types); }
    }
    public record RevealedHole(int seat, List<String> cards) { public RevealedHole { cards = List.copyOf(cards); } }
    public record PotAward(int seat, long amount) { }
    public record PotResult(int potIndex, long capContribution, long amount, List<Integer> eligibleSeats,
                            List<Integer> winnerSeats, List<PotAward> awards) {
        public PotResult { eligibleSeats = List.copyOf(eligibleSeats); winnerSeats = List.copyOf(winnerSeats); awards = List.copyOf(awards); }
    }
    public record SeatResult(int seat, long startStack, long grossContribution, long returned, long awarded,
                             long netChange, long endStack, Integer handCategory, List<String> bestFive) {
        public SeatResult { bestFive = bestFive == null ? null : List.copyOf(bestFive); }
    }
    public record Result(String endReason, List<String> board, List<RevealedHole> revealedHoles,
                         List<PotResult> pots, List<SeatResult> seatResults) {
        public Result { board = List.copyOf(board); revealedHoles = List.copyOf(revealedHoles); pots = List.copyOf(pots); seatResults = List.copyOf(seatResults); }
    }
    public record State(int handNo, String phase, String street, Integer buttonSeat, Integer smallBlindSeat,
                        Integer bigBlindSeat, Integer actorSeat, List<String> board, long potTotal, long currentBet,
                        long lastFullRaiseSize, List<PlayerView> players, List<ActionLog> actions, Result result,
                        List<Integer> matchWinnerSeats, String matchEndReason) {
        public State { board = List.copyOf(board); players = List.copyOf(players); actions = List.copyOf(actions); matchWinnerSeats = List.copyOf(matchWinnerSeats); }
    }
    public record PublicPlayer(int seat, long stack, long streetBet, long totalContribution, boolean folded, boolean allIn) { }
    public record BotObservation(int seat, List<String> holeCards, List<String> board, String street,
                                 int buttonSeat, long potTotal, long currentBet, long lastFullRaiseSize,
                                 List<PublicPlayer> players, List<ActionLog> actions, LegalActions legalActions) {
        public BotObservation { holeCards = List.copyOf(holeCards); board = List.copyOf(board); players = List.copyOf(players); actions = List.copyOf(actions); }
    }
    private static final class Player {
        final PlayerSpec spec; long stack, streetBet, contribution, startStack, gross, returned, awarded;
        boolean folded; final List<String> hole = new ArrayList<>();
        Player(PlayerSpec spec, long stack) { this.spec = spec; this.stack = stack; }
        boolean able() { return !folded && stack > 0; }
        PlayerView view() { return new PlayerView(spec.seat(), spec.nickname(), spec.bot(), stack, streetBet, contribution, folded, stack == 0, hole); }
    }
    private final Map<Integer, Player> players = new TreeMap<>();
    private final SeatRing ring;
    private final RandomGenerator random;
    private final Set<Integer> pendingActors = new LinkedHashSet<>();
    private final Set<Integer> surrenderSeats = new HashSet<>();
    private final List<String> deck = new ArrayList<>(), board = new ArrayList<>();
    private final List<ActionLog> actions = new ArrayList<>();
    private int handNo, deckIndex;
    private Integer button, smallBlind, bigBlind, actor;
    private String phase = "WAITING_READY", street = "PREFLOP", matchEndReason;
    private long pot, currentBet, lastFullRaiseSize = 20;
    private Result result;
    private List<Integer> matchWinners = List.of();

    public GameEngine(List<PlayerSpec> participants, RandomGenerator random) {
        this(participants, random, participants.stream().collect(java.util.stream.Collectors.toMap(PlayerSpec::seat, p -> 1000L)));
    }
    public GameEngine(List<PlayerSpec> participants, RandomGenerator random, Map<Integer, Long> initialStacks) {
        if (participants.size() != 2) throw new IllegalArgumentException("Only capacity 2 is enabled");
        this.random = Objects.requireNonNull(random);
        for (PlayerSpec spec : participants) {
            Long stack = initialStacks.get(spec.seat());
            if (spec.seat() < 0 || spec.seat() > 1 || spec.nickname() == null || stack == null || stack <= 0
                    || stack > 9000 || players.putIfAbsent(spec.seat(), new Player(spec, stack)) != null) {
                throw new IllegalArgumentException("Invalid participant");
            }
        }
        ring = new SeatRing(players.keySet());
    }
    public void startMatch(int buttonSeat) {
        if (!phase.equals("WAITING_READY") || !players.containsKey(buttonSeat)) throw new IllegalArgumentException("Cannot start");
        button = buttonSeat; startHand();
    }
    public void nextHand() {
        if (!phase.equals("HAND_RESULT")) throw new IllegalArgumentException("Cannot start next hand");
        button = ring.nextEligible(button, s -> players.get(s).stack > 0).orElseThrow(); startHand();
    }
    private void startHand() {
        handNo++; phase = "IN_HAND"; street = "PREFLOP"; result = null; actor = null;
        board.clear(); actions.clear(); pendingActors.clear(); pot = 0; currentBet = 20; lastFullRaiseSize = 20;
        smallBlind = button; bigBlind = ring.nextEligible(button, s -> players.get(s).stack > 0).orElseThrow();
        for (Player p : players.values()) {
            p.startStack = p.stack; p.streetBet = 0; p.contribution = 0; p.gross = 0; p.returned = 0; p.awarded = 0;
            p.folded = false; p.hole.clear();
        }
        deck.clear(); for (char rank : "23456789TJQKA".toCharArray()) for (char suit : "cdhs".toCharArray()) deck.add("" + rank + suit);
        for (int i = deck.size() - 1; i > 0; i--) Collections.swap(deck, i, random.nextInt(i + 1));
        deckIndex = 0;
        int seat = bigBlind;
        for (int round = 0; round < 2; round++) for (int i = 0; i < players.size(); i++) {
            players.get(seat).hole.add(draw()); seat = ring.nextEligible(seat, s -> true).orElseThrow();
        }
        pay(players.get(smallBlind), Math.min(10, players.get(smallBlind).stack));
        pay(players.get(bigBlind), Math.min(20, players.get(bigBlind).stack));
        for (Player p : players.values()) if (p.able()) pendingActors.add(p.spec.seat());
        actor = firstPending(smallBlind); advance();
    }
    private String draw() { return deck.get(deckIndex++); }
    private void pay(Player p, long amount) {
        p.stack -= amount; p.streetBet += amount; p.contribution += amount; p.gross += amount; pot += amount;
    }
    private Integer firstPending(int preferred) {
        if (pendingActors.contains(preferred)) return preferred;
        return ring.nextEligible(preferred, pendingActors::contains).stream().boxed().findFirst().orElse(null);
    }
    private long facingBet(Player p) {
        if (players.values().stream().noneMatch(other -> other != p && other.able())) {
            return players.values().stream().filter(other -> other != p && !other.folded).mapToLong(other -> other.streetBet).max().orElse(0);
        }
        return currentBet;
    }
    public LegalActions legalActions(int seat) {
        Player p = players.get(seat);
        if (!phase.equals("IN_HAND") || actor == null || actor != seat || p == null || !p.able()) {
            return new LegalActions(List.of(), 0, null, null, null);
        }
        long due = Math.max(0, facingBet(p) - p.streetBet), max = p.streetBet + p.stack;
        var types = new ArrayList<String>(); types.add("FOLD"); types.add(due == 0 ? "CHECK" : "CALL");
        Long minBet = null, minRaise = null, maxRaise = null;
        boolean opposingCanAct = players.values().stream().anyMatch(other -> other != p && other.able());
        if (opposingCanAct) {
            if (currentBet == 0) { types.add("BET"); minBet = Math.min(20, max); maxRaise = max; }
            else if (max > currentBet) {
                types.add("RAISE"); minRaise = Math.min(currentBet + lastFullRaiseSize, max); maxRaise = max;
            }
            types.add("ALL_IN");
        }
        return new LegalActions(types, Math.min(due, p.stack), minBet, minRaise, maxRaise);
    }
    public void act(int seat, String actionType, Long raiseTo, String source) {
        LegalActions legal = legalActions(seat);
        if (actionType == null || !legal.types().contains(actionType)
                || !List.of("HUMAN", "BOT", "TIMEOUT", "SURRENDER_AUTO").contains(source)) throw new IllegalArgumentException("Illegal action");
        boolean targeted = actionType.equals("BET") || actionType.equals("RAISE");
        if (targeted != (raiseTo != null)) throw new IllegalArgumentException("Invalid raiseTo");
        if (targeted && (raiseTo < (actionType.equals("BET") ? legal.minBetTo() : legal.minRaiseTo())
                || raiseTo > legal.maxRaiseTo())) throw new IllegalArgumentException("Invalid raise amount");
        Player p = players.get(seat); long paid = 0, oldBet = currentBet;
        switch (actionType) {
            case "FOLD" -> p.folded = true;
            case "CHECK" -> { }
            case "CALL" -> paid = legal.callCost();
            case "BET", "RAISE" -> paid = raiseTo - p.streetBet;
            case "ALL_IN" -> paid = p.stack;
            default -> throw new IllegalArgumentException("Unknown action");
        }
        pay(p, paid); pendingActors.remove(seat);
        if (p.streetBet > currentBet) {
            currentBet = p.streetBet;
            if (currentBet - oldBet >= lastFullRaiseSize) lastFullRaiseSize = currentBet - oldBet;
            for (Player other : players.values()) if (other != p && other.able()) pendingActors.add(other.spec.seat());
        }
        actions.add(new ActionLog(actions.size() + 1, seat, street, actionType, raiseTo, paid, source));
        actor = ring.nextEligible(seat, pendingActors::contains).stream().boxed().findFirst().orElse(null);
        advance();
        autoSurrender();
    }
    private void advance() {
        pendingActors.removeIf(s -> !players.get(s).able());
        List<Player> contenders = players.values().stream().filter(p -> !p.folded).toList();
        if (contenders.size() == 1) { settle(false); return; }
        List<Player> able = contenders.stream().filter(Player::able).toList();
        if (able.size() < 2 && (able.isEmpty() || able.get(0).streetBet >= facingBet(able.get(0)))) {
            while (board.size() < 5) dealStreet(); settle(true); return;
        }
        if (pendingActors.isEmpty()) {
            if (street.equals("RIVER")) { settle(true); return; }
            dealStreet(); currentBet = 0; lastFullRaiseSize = 20;
            for (Player p : players.values()) { p.streetBet = 0; if (p.able()) pendingActors.add(p.spec.seat()); }
            actor = firstPending(bigBlind);
        } else if (actor == null || !pendingActors.contains(actor)) actor = firstPending(bigBlind);
    }
    private void dealStreet() {
        draw();
        if (board.isEmpty()) { for (int i = 0; i < 3; i++) board.add(draw()); street = "FLOP"; }
        else { board.add(draw()); street = board.size() == 4 ? "TURN" : "RIVER"; }
    }
    private void settle(boolean showdown) {
        long cap = players.values().stream().mapToLong(p -> p.contribution).min().orElseThrow();
        for (Player p : players.values()) {
            long excess = p.contribution - cap;
            p.stack += excess; p.returned += excess; p.contribution -= excess; pot -= excess;
        }
        List<Player> eligible = players.values().stream().filter(p -> !p.folded).toList();
        Map<Integer, HandEvaluator.Rank> ranks = new HashMap<>();
        if (showdown) {
            street = "SHOWDOWN";
            for (Player p : eligible) { var cards = new ArrayList<>(board); cards.addAll(p.hole); ranks.put(p.spec.seat(), HandEvaluator.evaluate(cards)); }
        }
        var winners = new ArrayList<Integer>(); HandEvaluator.Rank best = null;
        for (Player p : eligible) {
            HandEvaluator.Rank rank = ranks.get(p.spec.seat());
            if (!showdown || best == null || rank.compareTo(best) > 0) { winners.clear(); winners.add(p.spec.seat()); best = rank; }
            else if (rank.compareTo(best) == 0) winners.add(p.spec.seat());
        }
        long amount = pot, share = amount / winners.size(), remainder = amount % winners.size();
        for (int winner : winners) players.get(winner).awarded = share;
        int extra = button;
        while (remainder-- > 0) { extra = ring.nextEligible(extra, winners::contains).orElseThrow(); players.get(extra).awarded++; }
        var awards = winners.stream().map(s -> new PotAward(s, players.get(s).awarded)).toList();
        var pots = List.of(new PotResult(0, cap, amount, eligible.stream().map(p -> p.spec.seat()).toList(), winners, awards));
        for (Player p : players.values()) { p.stack += p.awarded; p.contribution = 0; p.streetBet = 0; }
        var seatResults = players.values().stream().map(p -> new SeatResult(p.spec.seat(), p.startStack, p.gross,
            p.returned, p.awarded, p.stack - p.startStack, p.stack, ranks.containsKey(p.spec.seat()) ? ranks.get(p.spec.seat()).category() : null,
            ranks.containsKey(p.spec.seat()) ? ranks.get(p.spec.seat()).bestFive() : null)).toList();
        result = new Result(showdown ? "SHOWDOWN" : "FOLD", board,
            showdown ? eligible.stream().map(p -> new RevealedHole(p.spec.seat(), p.hole)).toList() : List.of(), pots, seatResults);
        pot = 0; currentBet = 0; actor = null; pendingActors.clear(); phase = "HAND_RESULT";
        if (!surrenderSeats.isEmpty()) endSurrender();
        else if (players.values().stream().filter(p -> p.stack > 0).count() == 1) {
            phase = "MATCH_RESULT"; matchEndReason = "BUST";
            matchWinners = players.values().stream().filter(p -> p.stack > 0).map(p -> p.spec.seat()).toList();
        }
    }
    public void surrender(int seat) {
        if (!players.containsKey(seat) || !List.of("IN_HAND", "HAND_RESULT").contains(phase)
                || !surrenderSeats.isEmpty()) throw new IllegalArgumentException("Cannot surrender");
        surrenderSeats.add(seat);
        if (phase.equals("HAND_RESULT")) endSurrender(); else autoSurrender();
    }
    private void autoSurrender() {
        if (phase.equals("IN_HAND") && actor != null && surrenderSeats.contains(actor)) {
            int seat = actor; act(seat, legalActions(seat).types().contains("CHECK") ? "CHECK" : "FOLD", null, "SURRENDER_AUTO");
        }
    }
    private void endSurrender() {
        phase = "MATCH_RESULT"; matchEndReason = "SURRENDER";
        matchWinners = players.keySet().stream().filter(s -> !surrenderSeats.contains(s)).toList();
    }
    public State state() {
        return new State(handNo, phase, street, button, smallBlind, bigBlind, actor, board, pot, currentBet,
            lastFullRaiseSize, players.values().stream().map(Player::view).toList(), actions, result, matchWinners, matchEndReason);
    }
    public BotObservation observation(int seat) {
        Player p = players.get(seat);
        if (p == null || button == null) throw new IllegalArgumentException("No observation");
        return new BotObservation(seat, p.hole, board, street, button, pot, currentBet, lastFullRaiseSize,
            players.values().stream().map(other -> new PublicPlayer(other.spec.seat(), other.stack, other.streetBet,
                other.contribution, other.folded, other.stack == 0)).toList(), actions, legalActions(seat));
    }
}
