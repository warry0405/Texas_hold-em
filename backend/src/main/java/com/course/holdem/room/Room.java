package com.course.holdem.room;

import com.course.holdem.bot.BasicMcPolicy;
import com.course.holdem.game.engine.GameEngine;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Future;

/** One formal room: seats, engine, deadlines and serialized state. */
final class Room {
    static final class Seat {
        final int seat;
        final Long userId;
        final String nickname;
        final String avatarId;
        boolean ready;
        boolean connected;

        Seat(int seat, Long userId, String nickname, String avatarId) {
            this.seat = seat;
            this.userId = userId;
            this.nickname = nickname;
            this.avatarId = avatarId;
            this.connected = userId == null;
            this.ready = userId == null;
        }

        boolean human() {
            return userId != null;
        }
    }

    final String id = java.util.UUID.randomUUID().toString();
    final String code;
    final String name;
    final String mode;
    final String visibility;
    final int capacity = 2;
    final List<Seat> seats = new ArrayList<>(Collections.nCopies(capacity, null));
    final Instant createdAt;
    Integer hostSeat;
    long version = 1;
    GameEngine engine;
    String matchId;
    String handId;
    String persistedHandId;
    boolean matchEnded;
    String turnId;
    Instant actionDeadline;
    Instant nextHandAt;
    Instant reconnectDeadline;
    Instant lastBusiness;
    int observedHand;
    final Set<Integer> surrenderSeats = new TreeSet<>();
    final Set<Integer> leaveSeats = new TreeSet<>();
    final List<Map<String, Object>> actionViews = new ArrayList<>();
    final Map<Integer, RoomService.Receipt> leaves = new HashMap<>();
    final Map<Integer, Long> cashOutStacks = new HashMap<>();
    String overrideReason;
    boolean aborted;
    String deckOrderJson;
    BotTicket bot;

    Room(String code, String name, String mode, String visibility, Instant now) {
        this.code = code;
        this.name = name;
        this.mode = mode;
        this.visibility = visibility;
        this.createdAt = now;
        this.lastBusiness = now;
    }

    String phase() {
        if (aborted || overrideReason != null) {
            return "MATCH_RESULT";
        }
        if (reconnectDeadline != null) {
            return "WAITING_RECONNECT";
        }
        if (engine != null) {
            return engine.state().phase();
        }
        long taken = seats.stream().filter(Objects::nonNull).count();
        return taken < 2 ? "WAITING_PLAYERS" : "WAITING_READY";
    }

    int seatOf(long userId) {
        for (Seat seat : seats) {
            if (seat != null && seat.human() && seat.userId == userId) {
                return seat.seat;
            }
        }
        return -1;
    }

    Seat seatAt(int seat) {
        return seats.get(seat);
    }

    boolean waiting() {
        return phase().equals("WAITING_PLAYERS") || phase().equals("WAITING_READY");
    }

    boolean hasFreeSeat() {
        return seats.stream().anyMatch(Objects::isNull);
    }

    static final class BotTicket {
        final String turnId;
        final Instant earliest;
        final Instant deadline;
        volatile BasicMcPolicy.Decision decision;
        Future<?> future;

        BotTicket(String turnId, Instant now) {
            this.turnId = turnId;
            this.earliest = now.plusMillis(500);
            this.deadline = now.plusMillis(1500);
        }
    }
}
