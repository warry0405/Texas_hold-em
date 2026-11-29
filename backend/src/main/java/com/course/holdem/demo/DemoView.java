package com.course.holdem.demo;

import com.course.holdem.game.engine.GameEngine;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import static com.course.holdem.demo.DemoJson.map;

/** Explicit receiver-specific wire projection. Engine records never cross the transport boundary. */
final class DemoView {
    private static final DateTimeFormatter UTC_MILLIS = DateTimeFormatter
            .ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    private DemoView() { }

    static String time(Instant value) { return value == null ? null : UTC_MILLIS.format(value); }

    static Map<String, Object> joined(DemoRoom room) {
        return map("roomId", room.id, "roomCode", room.code, "mode", room.mode,
                "tableCapacity", room.capacity, "phase", room.phase());
    }

    /** Caller holds the room monitor so a single version and privacy decision is projected. */
    static Map<String, Object> snapshot(DemoRoom room, DemoIdentity self, Instant now) {
        int selfSeat = room.seatOf(self);
        if (selfSeat < 0) throw new DemoException(403, "FORBIDDEN", "你不在该房间内");
        GameEngine.State state = room.engine == null ? null : room.engine.state();
        String phase = room.phase();
        boolean inHand = "IN_HAND".equals(phase);
        var seats = new ArrayList<Object>();
        for (DemoRoom.Slot slot : room.slots) {
            if (slot == null) { seats.add(null); continue; }
            GameEngine.PlayerView player = state == null ? null : state.players().stream()
                    .filter(value -> value.seat() == slot.seat).findFirst().orElse(null);
            List<String> holeCards = null;
            if (player != null) {
                if (selfSeat == slot.seat && player.holeCards().size() == 2) holeCards = player.holeCards();
                else if (state.result() != null) holeCards = state.result().revealedHoles().stream()
                        .filter(value -> value.seat() == slot.seat).map(GameEngine.RevealedHole::cards)
                        .findFirst().orElse(null);
            }
            // An empty stack during a live hand means all-in; the pending pot can still restore it.
            boolean eliminated = player != null && player.stack() == 0 && !inHand && state.result() != null;
            String status = player == null ? "WAITING" : room.surrenderSeats.contains(slot.seat)
                    ? "SURRENDERED" : eliminated ? "ELIMINATED" : "ACTIVE";
            seats.add(map("seat", slot.seat, "participantType", slot.identity == null ? "BOT" : "HUMAN",
                    "userId", slot.identity == null ? null : slot.identity.userId,
                    "nickname", slot.nickname(), "avatarId", "avatar-0" + (Math.floorMod(slot.seat, 8) + 1),
                    "connected", slot.connected, "ready", slot.ready, "inHand", player != null,
                    "participantStatus", status, "stack", player == null ? 0L : player.stack(),
                    "streetBet", player == null ? 0L : player.streetBet(),
                    "totalContribution", player == null ? 0L : player.totalContribution(),
                    "folded", player != null && player.folded(),
                    "allIn", player != null && player.allIn(), "holeCards", holeCards));
        }
        GameEngine.LegalActions legal = inHand && state != null ? room.engine.legalActions(selfSeat)
                : new GameEngine.LegalActions(List.of(), 0, null, null, null);
        List<Map<String, Object>> actions = room.actionViews.stream()
                .skip(Math.max(0, room.actionViews.size() - 200)).map(value -> (Map<String, Object>) new java.util.LinkedHashMap<>(value))
                .toList();
        long firstSequence = actions.isEmpty() ? 1 : ((Number) actions.get(0).get("seq")).longValue();
        List<Integer> thinking = inHand && state != null && state.actorSeat() != null
                && room.slots.stream().filter(Objects::nonNull).anyMatch(slot -> slot.seat == state.actorSeat() && slot.identity == null)
                ? List.of(state.actorSeat()) : List.of();
        boolean canStart = "WAITING_READY".equals(phase) && Objects.equals(room.hostSeat, selfSeat)
                && room.slots.stream().filter(Objects::nonNull).count() == room.capacity
                && room.slots.stream().filter(Objects::nonNull).allMatch(slot -> slot.ready);
        return map("roomId", room.id, "roomCode", room.code, "name", room.name, "mode", room.mode,
                "tableCapacity", room.capacity, "startMinPlayers", 2, "hostSeat", room.hostSeat,
                "canStartMatch", canStart, "phase", phase, "stateVersion", room.version, "serverTime", time(now),
                "matchId", room.matchId, "handId", room.handId, "handNo", state == null ? null : state.handNo(),
                "matchInitialTotal", state == null ? 0 : state.players().size() * 1000,
                "cashOutTotal", room.cashOutStacks.values().stream().mapToLong(Long::longValue).sum(),
                "selfSeat", selfSeat, "seats", seats, "street", state == null ? null : state.street(),
                "buttonSeat", state == null ? null : state.buttonSeat(),
                "smallBlindSeat", state == null ? null : state.smallBlindSeat(),
                "bigBlindSeat", state == null ? null : state.bigBlindSeat(),
                "actorSeat", inHand && state != null ? state.actorSeat() : null,
                "turnId", inHand ? room.turnId : null, "actionDeadlineAt", inHand ? time(room.actionDeadline) : null,
                "nextHandAt", "HAND_RESULT".equals(phase) ? time(room.nextHandAt) : null,
                "reconnectDeadlineAt", "WAITING_RECONNECT".equals(phase) ? time(room.reconnectDeadline) : null,
                "board", state == null ? List.of() : state.board(), "potTotal", state == null ? 0L : state.potTotal(),
                "currentBet", state == null ? 0L : state.currentBet(),
                "lastFullRaiseSize", state == null ? 0L : state.lastFullRaiseSize(),
                "legalActions", map("types", legal.types(), "callCost", legal.callCost(), "minBetTo", legal.minBetTo(),
                        "minRaiseTo", legal.minRaiseTo(), "maxRaiseTo", legal.maxRaiseTo()),
                "surrenderSeats", room.surrenderSeats.stream().sorted().toList(),
                "leaveAfterHandSeats", room.leaveSeats.stream().sorted().toList(), "botThinkingSeats", thinking,
                "result", state == null || state.result() == null ? null : handResult(room, state),
                "matchResult", "MATCH_RESULT".equals(phase) && state != null ? matchResult(room, state) : null,
                "actions", actions, "actionLogStartSeq", firstSequence, "actionLogTruncated", firstSequence > 1,
                "pendingPersistence", null);
    }

    private static Map<String, Object> handResult(DemoRoom room, GameEngine.State state) {
        GameEngine.Result result = state.result();
        return map("handId", room.handId, "handNo", state.handNo(), "endReason", result.endReason(),
                "board", result.board(), "revealedHoles", result.revealedHoles().stream()
                        .map(value -> map("seat", value.seat(), "cards", value.cards())).toList(),
                "pots", result.pots().stream().map(value -> map("potIndex", value.potIndex(),
                        "capContribution", value.capContribution(), "amount", value.amount(),
                        "eligibleSeats", value.eligibleSeats(), "winnerSeats", value.winnerSeats(),
                        "awards", value.awards().stream().map(award -> map("seat", award.seat(), "amount", award.amount())).toList())).toList(),
                "seatResults", result.seatResults().stream().map(value -> map("seat", value.seat(),
                        "startStack", value.startStack(), "grossContribution", value.grossContribution(),
                        "returned", value.returned(), "awarded", value.awarded(), "netChange", value.netChange(),
                        "endStack", value.endStack(), "handCategory", value.handCategory(), "bestFive", value.bestFive())).toList());
    }

    private static Map<String, Object> matchResult(DemoRoom room, GameEngine.State state) {
        String reason = room.overrideReason == null ? state.matchEndReason() : room.overrideReason;
        List<Integer> winners = room.aborted ? List.of() : state.matchWinnerSeats();
        String status = room.aborted ? "ABORTED" : List.of("SURRENDER", "DISCONNECT").contains(reason)
                ? "FORFEITED" : "COMPLETED";
        List<Map<String, Object>> standings = state.players().stream().sorted(Comparator.comparingInt(GameEngine.PlayerView::seat))
                .map(player -> map("seat", player.seat(), "finishRank", room.aborted ? null : winners.contains(player.seat()) ? 1 : 2,
                        "pointsDelta", winners.contains(player.seat()) ? 3 : 0,
                        "currentStack", room.cashOutStacks.containsKey(player.seat()) ? 0L : player.stack(),
                        "cashOutStack", room.cashOutStacks.getOrDefault(player.seat(), 0L))).toList();
        return map("matchId", room.matchId, "status", status, "endReason", reason,
                "winnerSeats", winners, "standings", standings);
    }
}
