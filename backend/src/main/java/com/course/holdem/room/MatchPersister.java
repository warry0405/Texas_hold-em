package com.course.holdem.room;

import com.course.holdem.game.engine.GameEngine;
import com.course.holdem.history.ActionRow;
import com.course.holdem.history.HandRow;
import com.course.holdem.history.HistoryMapper;
import com.course.holdem.history.MatchRow;
import com.course.holdem.history.PlayerRow;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Writes match, hand, action and result rows at the room coordinator's serialization points. */
@Service
@Profile("formal")
public class MatchPersister {
    private final HistoryMapper mapper;
    private final ObjectMapper json;

    public MatchPersister(HistoryMapper mapper, ObjectMapper json) {
        this.mapper = mapper;
        this.json = json;
    }

    @Transactional
    public long startMatch(Room room, GameEngine.State state) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        MatchRow match = new MatchRow();
        match.setRoomId(room.id);
        match.setRoomCode(room.code);
        match.setMode(room.mode);
        match.setStatus("ACTIVE");
        match.setTableCapacity(room.capacity);
        match.setInitialTotal(state.players().size() * 1000L);
        match.setSmallBlind(10);
        match.setBigBlind(20);
        match.setInitialStack(1000);
        match.setBotProfile("HUMAN_VS_BOT".equals(room.mode) ? "BASIC_MC_V1" : null);
        match.setDeckSnapshotJson(room.deckOrderJson);
        match.setStartedAt(now);
        mapper.insertMatch(match);
        for (GameEngine.PlayerView player : state.players()) {
            Room.Seat seat = room.seats.get(player.seat());
            PlayerRow row = new PlayerRow();
            row.setMatchId(match.getId());
            row.setSeat(player.seat());
            row.setParticipantType(player.bot() ? "BOT" : "HUMAN");
            row.setUserId(player.bot() ? null : seat.userId);
            row.setDisplayNameSnapshot(player.nickname());
            row.setAvatarSnapshot(seat.avatarId);
            row.setCurrentStack(1000);
            row.setCashOutStack(0);
            mapper.insertPlayer(row);
        }
        return match.getId();
    }

    @Transactional
    public String startHand(Room room, GameEngine.State state) {
        long matchId = Long.parseLong(room.matchId);
        HandRow hand = new HandRow();
        hand.setMatchId(matchId);
        hand.setHandNo(state.handNo());
        hand.setButtonSeat(state.buttonSeat());
        hand.setStatus("ACTIVE");
        hand.setStartStacksJson(json(buildStartStacks(state)));
        hand.setStartedAt(LocalDateTime.now(ZoneOffset.UTC));
        mapper.insertHand(hand);
        return Long.toString(hand.getId());
    }

    @Transactional
    public void settleHand(Room room, GameEngine.State state) {
        long handId = Long.parseLong(room.handId);
        Map<String, Object> result = HandResultView.of(room.handId, state);
        mapper.finishHand(handId, state.result().endReason(), json(state.board()),
                json(result.get("revealedHoles")), json(result), LocalDateTime.now(ZoneOffset.UTC));
        for (Map<String, Object> action : room.actionViews) {
            ActionRow row = new ActionRow();
            row.setHandId(handId);
            row.setSeq(((Number) action.get("seq")).intValue());
            row.setTurnId((String) action.get("turnId"));
            row.setSeat(((Number) action.get("seat")).intValue());
            row.setStreet((String) action.get("street"));
            row.setActionType((String) action.get("actionType"));
            row.setRaiseTo(action.get("raiseTo") == null ? null : ((Number) action.get("raiseTo")).longValue());
            row.setChipsPaid(((Number) action.get("chipsPaid")).longValue());
            row.setSource((String) action.get("source"));
            row.setCreatedAt(parse((String) action.get("createdAt")));
            mapper.insertAction(row);
        }
    }

    @Transactional
    public void endMatch(Room room, GameEngine.State state) {
        long matchId = Long.parseLong(room.matchId);
        String reason = matchEndReason(room, state);
        String status = matchStatus(room, reason);
        List<Integer> winners = room.aborted ? List.of() : state.matchWinnerSeats();
        mapper.finishMatch(matchId, status, reason, json(winners), LocalDateTime.now(ZoneOffset.UTC));
        for (GameEngine.PlayerView player : state.players()) {
            boolean won = winners.contains(player.seat());
            Long cashOut = room.cashOutStacks.get(player.seat());
            mapper.finishPlayer(matchId, player.seat(),
                    cashOut != null ? 0 : player.stack(),
                    cashOut == null ? 0 : cashOut,
                    room.aborted ? null : (won ? 1 : 2),
                    room.aborted ? null : (won ? null : LocalDateTime.now(ZoneOffset.UTC)));
        }
    }

    @Transactional
    public void abortMatch(Room room, String endReason) {
        if (room.matchId == null) {
            return;
        }
        long matchId = Long.parseLong(room.matchId);
        mapper.finishMatch(matchId, "ABORTED", endReason, json(List.of()), LocalDateTime.now(ZoneOffset.UTC));
        for (Room.Seat seat : room.seats) {
            if (seat != null) {
                mapper.finishPlayer(matchId, seat.seat, 0, 0, null, null);
            }
        }
    }

    private String matchEndReason(Room room, GameEngine.State state) {
        if (room.aborted) {
            return room.overrideReason == null ? "ALL_LEFT" : room.overrideReason;
        }
        return Objects.requireNonNullElse(state.matchEndReason(), "BUST");
    }

    private String matchStatus(Room room, String reason) {
        if (room.aborted) {
            return "ABORTED";
        }
        return "BUST".equals(reason) ? "COMPLETED" : "FORFEITED";
    }

    private Map<Integer, Long> buildStartStacks(GameEngine.State state) {
        Map<Integer, Long> stacks = new HashMap<>();
        for (GameEngine.PlayerView player : state.players()) {
            stacks.put(player.seat(), player.stack() + player.streetBet());
        }
        return stacks;
    }

    private LocalDateTime parse(String value) {
        return Instant.parse(value).atZone(ZoneOffset.UTC).toLocalDateTime();
    }

    private String json(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (Exception error) {
            throw new IllegalStateException("Cannot serialize history payload", error);
        }
    }
}
