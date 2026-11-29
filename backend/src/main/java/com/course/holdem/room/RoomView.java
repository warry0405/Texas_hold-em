package com.course.holdem.room;

import com.course.holdem.game.engine.GameEngine;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Receiver-specific, privacy-filtered projection of a room. */
final class RoomView {
    private static final DateTimeFormatter UTC_MILLIS = DateTimeFormatter
            .ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    private RoomView() { }

    static String time(Instant value) {
        return value == null ? null : UTC_MILLIS.format(value);
    }

    static Map<String, Object> joined(Room room) {
        return map("roomId", room.id, "roomCode", room.code, "mode", room.mode,
                "tableCapacity", room.capacity, "phase", room.phase());
    }

    static Map<String, Object> snapshot(Room room, long userId, Instant now) {
        int selfSeat = room.seatOf(userId);
        if (selfSeat < 0) {
            throw new com.course.holdem.common.ApiException(403, "FORBIDDEN", "你不在该房间内");
        }
        GameEngine.State state = room.engine == null ? null : room.engine.state();
        String phase = room.phase();
        boolean inHand = "IN_HAND".equals(phase);
        var seats = new ArrayList<Object>();
        for (Room.Seat slot : room.seats) {
            if (slot == null) {
                seats.add(null);
                continue;
            }
            GameEngine.PlayerView player = state == null ? null : state.players().stream()
                    .filter(value -> value.seat() == slot.seat).findFirst().orElse(null);
            List<String> holeCards = null;
            if (player != null) {
                if (selfSeat == slot.seat && player.holeCards().size() == 2) {
                    holeCards = player.holeCards();
                } else if (state.result() != null) {
                    holeCards = state.result().revealedHoles().stream()
                            .filter(value -> value.seat() == slot.seat).map(GameEngine.RevealedHole::cards)
                            .findFirst().orElse(null);
                }
            }
            boolean eliminated = player != null && player.stack() == 0 && !inHand && state.result() != null;
            String status = player == null ? "WAITING" : room.surrenderSeats.contains(slot.seat)
                    ? "SURRENDERED" : eliminated ? "ELIMINATED" : "ACTIVE";
            seats.add(map("seat", slot.seat, "participantType", slot.human() ? "HUMAN" : "BOT",
                    "userId", slot.human() ? Long.toString(slot.userId) : null,
                    "nickname", slot.nickname, "avatarId", slot.avatarId,
                    "connected", slot.connected, "ready", slot.ready, "inHand", player != null,
                    "participantStatus", status, "stack", player == null ? 0L : player.stack(),
                    "streetBet", player == null ? 0L : player.streetBet(),
                    "totalContribution", player == null ? 0L : player.totalContribution(),
                    "folded", player != null && player.folded(),
                    "allIn", player != null && player.allIn(), "holeCards", holeCards));
        }
        GameEngine.LegalActions legal = inHand && state != null
                ? room.engine.legalActions(selfSeat)
                : new GameEngine.LegalActions(List.of(), 0, null, null, null);
        List<Map<String, Object>> actions = room.actionViews.stream()
                .skip(Math.max(0, room.actionViews.size() - 200))
                .map(value -> (Map<String, Object>) new LinkedHashMap<>(value))
                .toList();
        long firstSequence = actions.isEmpty() ? 1 : ((Number) actions.get(0).get("seq")).longValue();
        List<Integer> thinking = inHand && state != null && state.actorSeat() != null
                && room.seats.stream().filter(Objects::nonNull)
                        .anyMatch(slot -> slot.seat == state.actorSeat() && !slot.human())
                ? List.of(state.actorSeat()) : List.of();
        boolean canStart = "WAITING_READY".equals(phase) && Objects.equals(room.hostSeat, selfSeat)
                && room.seats.stream().filter(Objects::nonNull).count() == room.capacity
                && room.seats.stream().filter(Objects::nonNull).allMatch(slot -> slot.ready);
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
                "turnId", inHand ? room.turnId : null,
                "actionDeadlineAt", inHand ? time(room.actionDeadline) : null,
                "nextHandAt", "HAND_RESULT".equals(phase) ? time(room.nextHandAt) : null,
                "reconnectDeadlineAt", "WAITING_RECONNECT".equals(phase) ? time(room.reconnectDeadline) : null,
                "board", state == null ? List.of() : state.board(),
                "potTotal", state == null ? 0L : state.potTotal(),
                "currentBet", state == null ? 0L : state.currentBet(),
                "lastFullRaiseSize", state == null ? 0L : state.lastFullRaiseSize(),
                "legalActions", map("types", legal.types(), "callCost", legal.callCost(),
                        "minBetTo", legal.minBetTo(), "minRaiseTo", legal.minRaiseTo(),
                        "maxRaiseTo", legal.maxRaiseTo()),
                "surrenderSeats", room.surrenderSeats.stream().sorted().toList(),
                "leaveAfterHandSeats", room.leaveSeats.stream().sorted().toList(),
                "botThinkingSeats", thinking,
                "result", state == null || state.result() == null ? null : handResult(room, state),
                "matchResult", "MATCH_RESULT".equals(phase) && state != null ? matchResult(room, state) : null,
                "actions", actions, "actionLogStartSeq", firstSequence, "actionLogTruncated", firstSequence > 1,
                "pendingPersistence", null);
    }

    private static Map<String, Object> handResult(Room room, GameEngine.State state) {
        return HandResultView.of(room.handId, state);
    }

    private static Map<String, Object> matchResult(Room room, GameEngine.State state) {
        String reason = room.overrideReason == null ? state.matchEndReason() : room.overrideReason;
        List<Integer> winners = room.aborted ? List.of() : state.matchWinnerSeats();
        String status = room.aborted ? "ABORTED"
                : List.of("SURRENDER", "DISCONNECT").contains(reason) ? "FORFEITED" : "COMPLETED";
        List<Map<String, Object>> standings = state.players().stream()
                .sorted(Comparator.comparingInt(GameEngine.PlayerView::seat))
                .map(player -> map("seat", player.seat(),
                        "finishRank", room.aborted ? null : winners.contains(player.seat()) ? 1 : 2,
                        "pointsDelta", winners.contains(player.seat()) ? 3 : 0,
                        "currentStack", room.cashOutStacks.containsKey(player.seat()) ? 0L : player.stack(),
                        "cashOutStack", room.cashOutStacks.getOrDefault(player.seat(), 0L))).toList();
        return map("matchId", room.matchId, "status", status, "endReason", reason,
                "winnerSeats", winners, "standings", standings);
    }

    private static Map<String, Object> map(Object... pairs) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], pairs[i + 1]);
        }
        return result;
    }
}
