package com.course.holdem.room;

import com.course.holdem.bot.BasicMcPolicy;
import com.course.holdem.common.ApiException;
import com.course.holdem.game.engine.GameEngine;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import static com.course.holdem.room.Wire.map;

/** Formal room/turn orchestration: one serial queue per room, server-authoritative time. */
@Service
@Profile("formal")
public class RoomService {
    static final class Receipt {
        final JsonNode command;
        final long userId;
        final String roomId;
        final String requestId;
        final Map<String, Object> ack;
        volatile Map<String, Object> terminal;
        volatile Instant expires;

        Receipt(JsonNode command, long userId, Map<String, Object> ack, Instant now) {
            this.command = command;
            this.userId = userId;
            this.roomId = command.path("roomId").asText();
            this.requestId = command.path("requestId").asText();
            this.ack = ack;
            this.expires = now.plusSeconds(600);
        }
    }

    static final class Rate {
        long second;
        int count;

        synchronized boolean allow(long epoch) {
            if (second != epoch) {
                second = epoch;
                count = 0;
            }
            return ++count <= 40;
        }
    }

    private final ObjectMapper mapper;
    private final Clock clock;
    private final ConnectionRegistry connections;
    private final MatchPersister persistence;
    private final SecureRandom random = new SecureRandom();
    private final AtomicLong ids = new AtomicLong(100);
    private final Map<String, Room> rooms = new ConcurrentHashMap<>();
    private final Map<Long, String> membership = new ConcurrentHashMap<>();
    private final Map<String, Receipt> receipts = new ConcurrentHashMap<>();
    private final Map<Long, Rate> rates = new ConcurrentHashMap<>();
    private final Object matchmakingLock = new Object();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "room-timer");
        thread.setDaemon(true);
        return thread;
    });
    private final ThreadPoolExecutor bots = new ThreadPoolExecutor(2, 2, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(16), r -> {
                Thread thread = new Thread(r, "room-bot");
                thread.setDaemon(true);
                return thread;
            }, new ThreadPoolExecutor.AbortPolicy());

    public RoomService(ObjectMapper mapper, Clock clock, ConnectionRegistry connections,
                       MatchPersister persistence) {
        this.mapper = mapper;
        this.clock = clock;
        this.connections = connections;
        this.persistence = persistence;
        scheduler.scheduleWithFixedDelay(this::tickSafely, 250, 250, TimeUnit.MILLISECONDS);
    }

    // ---- HTTP entry points -------------------------------------------------

    synchronized Map<String, Object> create(long userId, String nickname, String avatarId,
                                            String name, String mode, String visibility, String deckOrderJson) {
        if (membership.containsKey(userId)) {
            throw fail(409, "ALREADY_IN_ROOM", "请先离开当前房间");
        }
        if (rooms.size() >= 64) {
            throw fail(409, "ROOM_FULL", "房间数量已满，请稍后重试");
        }
        String code;
        do {
            code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        } while (findCode(code) != null);
        String effectiveVisibility = mode.equals("HUMAN_VS_BOT") ? "PRIVATE" : visibility;
        Room room = new Room(code, name, mode, effectiveVisibility, clock.instant());
        room.deckOrderJson = deckOrderJson;
        occupy(room, userId, nickname, avatarId);
        room.hostSeat = room.seatOf(userId);
        if (mode.equals("HUMAN_VS_BOT")) {
            for (int seat = 0; seat < room.capacity; seat++) {
                if (room.seats.get(seat) == null) {
                    room.seats.set(seat, new Room.Seat(seat, null, "基础电脑", "avatar-08"));
                    break;
                }
            }
        }
        rooms.put(room.id, room);
        return RoomView.joined(room);
    }

    synchronized Map<String, Object> join(long userId, String nickname, String avatarId, String code) {
        if (membership.containsKey(userId)) {
            throw fail(409, "ALREADY_IN_ROOM", "请先离开当前房间");
        }
        Room room = findCode(code);
        if (room == null) {
            throw fail(404, "ROOM_NOT_FOUND", "房间不存在");
        }
        synchronized (room) {
            if (rooms.get(room.id) != room) {
                throw fail(404, "ROOM_NOT_FOUND", "房间已关闭");
            }
            if (!room.mode.equals("HUMAN_VS_HUMAN")) {
                throw fail(409, "ROOM_FULL", "人机房不能加入其他玩家");
            }
            if (!room.hasFreeSeat()) {
                throw fail(409, "ROOM_FULL", "房间已满");
            }
            if (!room.waiting()) {
                throw fail(409, "MATCH_STARTED", "本场已开始");
            }
            occupy(room, userId, nickname, avatarId);
            room.version++;
            broadcast(room);
            return RoomView.joined(room);
        }
    }

    synchronized Map<String, Object> matchmaking(long userId, String nickname, String avatarId, String mode) {
        synchronized (matchmakingLock) {
            if (membership.containsKey(userId)) {
                throw fail(409, "ALREADY_IN_ROOM", "你已经在房间里");
            }
            Room candidate = rooms.values().stream()
                    .filter(room -> room.mode.equals("HUMAN_VS_HUMAN"))
                    .filter(room -> room.visibility.equals("PUBLIC"))
                    .filter(Room::waiting)
                    .filter(Room::hasFreeSeat)
                    .min(Comparator.comparing((Room room) -> room.createdAt).thenComparing(room -> room.id))
                    .orElse(null);
            if (candidate != null) {
                return join(userId, nickname, avatarId, candidate.code);
            }
            return create(userId, nickname, avatarId, nickname + "的牌桌", mode, "PUBLIC", null);
        }
    }

    synchronized Map<String, Object> cancelMatchmaking(long userId) {
        String roomId = membership.get(userId);
        if (roomId == null) {
            return map();
        }
        Room room = rooms.get(roomId);
        if (room == null) {
            membership.remove(userId);
            return map();
        }
        synchronized (room) {
            if (!room.waiting()) {
                throw fail(409, "MATCH_STARTED", "比赛已经开始，无法取消匹配");
            }
            leaveNow(room, room.seatOf(userId), "VOLUNTARY");
        }
        return map();
    }

    Map<String, Object> list(int page, int pageSize, Integer tableCapacity) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, pageSize));
        List<Room> visible = rooms.values().stream()
                .filter(room -> room.visibility.equals("PUBLIC"))
                .filter(room -> room.mode.equals("HUMAN_VS_HUMAN"))
                .filter(Room::waiting)
                .filter(Room::hasFreeSeat)
                .filter(room -> tableCapacity == null || room.capacity == tableCapacity)
                .sorted(Comparator.comparing((Room room) -> room.createdAt).thenComparing(room -> room.id))
                .toList();
        List<Map<String, Object>> items = visible.stream()
                .skip((long) (safePage - 1) * safeSize)
                .limit(safeSize)
                .map(room -> map("roomId", room.id, "roomCode", room.code, "name", room.name,
                        "mode", room.mode, "tableCapacity", room.capacity,
                        "seatsTaken", room.seats.stream().filter(Objects::nonNull).count(),
                        "phase", room.phase()))
                .toList();
        return map("items", items, "page", safePage, "pageSize", safeSize, "total", visible.size());
    }

    Map<String, Object> snapshot(long userId, String roomId) {
        Room room = rooms.get(roomId);
        if (room == null) {
            throw fail(404, "ROOM_NOT_FOUND", "房间不存在");
        }
        synchronized (room) {
            if (room.seatOf(userId) < 0) {
                throw fail(403, "FORBIDDEN", "没有该房间的访问权限");
            }
            return RoomView.snapshot(room, userId, clock.instant());
        }
    }

    public String currentRoomId(long userId) {
        return membership.get(userId);
    }

    // ---- WebSocket lifecycle ----------------------------------------------

    void connected(long userId) {
        String roomId = membership.get(userId);
        if (roomId == null) {
            return;
        }
        Room room = rooms.get(roomId);
        if (room == null) {
            return;
        }
        synchronized (room) {
            int seat = room.seatOf(userId);
            if (seat >= 0) {
                room.seats.get(seat).connected = true;
                room.version++;
                resume(room);
                broadcast(room);
            }
        }
    }

    void disconnected(long userId) {
        String roomId = membership.get(userId);
        if (roomId == null) {
            return;
        }
        Room room = rooms.get(roomId);
        if (room == null) {
            return;
        }
        synchronized (room) {
            int seat = room.seatOf(userId);
            if (seat >= 0) {
                room.seats.get(seat).connected = false;
                room.version++;
                broadcast(room);
            }
        }
    }

    void expired(long userId) {
        connections.send(userId, event("SESSION_EXPIRED", null, null, null,
                map("code", "UNAUTHENTICATED", "message", "登录已过期，请重新登录")));
        var session = connections.get(userId);
        connections.close(session, 4003, "session expired");
        connections.remove(userId, session);
        disconnected(userId);
    }

    void receive(long userId, String text) {
        if (!rates.computeIfAbsent(userId, key -> new Rate()).allow(clock.instant().getEpochSecond())) {
            sendError(userId, "RATE_LIMITED", "请求过于频繁");
            return;
        }
        JsonNode command;
        try {
            command = mapper.readTree(text);
            validate(command);
        } catch (ApiException error) {
            sendError(userId, error.code(), error.getMessage());
            return;
        } catch (Exception error) {
            sendError(userId, "INVALID_MESSAGE", "消息不符合接口契约");
            return;
        }
        String type = command.path("type").asText();
        String requestId = command.path("requestId").asText();
        if (type.equals("PING")) {
            connections.send(userId, event("PONG", requestId, null, null, map()));
            return;
        }
        String roomId = command.path("roomId").asText();
        if (type.equals("SNAPSHOT_REQUEST")) {
            try {
                Room room = room(roomId);
                synchronized (room) {
                    member(room, userId);
                    sendSnapshot(room, userId, requestId);
                }
            } catch (ApiException error) {
                sendError(userId, error.code(), error.getMessage());
            }
            return;
        }
        String key = userId + "/" + roomId + "/" + requestId;
        Receipt existing = receipts.get(key);
        if (existing != null) {
            if (!existing.command.equals(command)) {
                Room room = rooms.get(roomId);
                connections.send(userId, ack(roomId, requestId,
                        room != null && room.seatOf(userId) >= 0 ? room.version : null,
                        false, "REQUEST_ID_CONFLICT", "同一请求号不能用于其他内容"));
                return;
            }
            connections.send(userId, existing.ack);
            if (existing.terminal != null) {
                connections.send(userId, existing.terminal);
            } else {
                Room room = rooms.get(roomId);
                if (room != null) {
                    synchronized (room) {
                        if (room.seatOf(userId) >= 0) {
                            sendSnapshot(room, userId, requestId);
                        }
                    }
                }
            }
            return;
        }
        Room room = rooms.get(roomId);
        if (room == null) {
            connections.send(userId, ack(roomId, requestId, null, false, "ROOM_NOT_FOUND", "房间不存在"));
            return;
        }
        synchronized (room) {
            if (room.seatOf(userId) < 0) {
                connections.send(userId, ack(roomId, requestId, null, false, "FORBIDDEN", "没有该房间的访问权限"));
                return;
            }
            try {
                if (command.path("expectedVersion").asLong() != room.version) {
                    throw fail(409, "STALE_VERSION", "房间状态已更新，请重试");
                }
                int seat = member(room, userId);
                JsonNode payload = command.path("payload");
                switch (type) {
                    case "READY_MATCH" -> {
                        if (room.phase().equals("MATCH_RESULT") && payload.path("ready").asBoolean()) {
                            reset(room);
                        }
                        if (!List.of("WAITING_READY", "WAITING_PLAYERS").contains(room.phase())) {
                            throw fail(409, "ILLEGAL_ACTION", "当前阶段不能准备");
                        }
                        if (room.seats.get(seat).ready != payload.path("ready").asBoolean()) {
                            room.seats.get(seat).ready = payload.path("ready").asBoolean();
                            room.version++;
                        }
                    }
                    case "START_MATCH" -> {
                        if (!Objects.equals(room.hostSeat, seat)) {
                            throw fail(409, "NOT_HOST", "只有房主可以开始");
                        }
                        if (!room.phase().equals("WAITING_READY")
                                || room.seats.stream().anyMatch(s -> s == null || !s.ready)) {
                            throw fail(409, "NOT_READY", "请等待双方准备");
                        }
                        var specs = room.seats.stream()
                                .map(s -> new GameEngine.PlayerSpec(s.seat, s.nickname, !s.human()))
                                .toList();
                        room.engine = new GameEngine(specs, new SecureRandom());
                        room.engine.startMatch(random.nextInt(room.capacity));
                        room.matchId = Long.toString(persistence.startMatch(room, room.engine.state()));
                        room.persistedHandId = null;
                        room.matchEnded = false;
                        room.seats.forEach(s -> s.ready = false);
                        room.version++;
                        advance(room);
                    }
                    case "GAME_ACTION" -> {
                        if (room.engine == null || !room.phase().equals("IN_HAND")) {
                            throw fail(409, "ILLEGAL_ACTION", "当前没有正在进行的手牌");
                        }
                        if (!Objects.equals(room.handId, command.path("handId").asText())) {
                            throw fail(409, "HAND_MISMATCH", "手牌已经切换");
                        }
                        if (!Objects.equals(room.turnId, command.path("turnId").asText())
                                || !clock.instant().isBefore(room.actionDeadline)) {
                            throw fail(409, "TURN_EXPIRED", "行动回合已经结束");
                        }
                        if (!Objects.equals(room.engine.state().actorSeat(), seat)) {
                            throw fail(409, "NOT_YOUR_TURN", "尚未轮到你");
                        }
                        String action = payload.path("actionType").asText();
                        Long amount = payload.has("raiseTo") ? payload.path("raiseTo").asLong() : null;
                        try {
                            room.engine.act(seat, action, amount, "HUMAN");
                        } catch (IllegalArgumentException error) {
                            throw fail(409, amount == null ? "ILLEGAL_ACTION" : "INVALID_RAISE",
                                    "请选择服务端允许的动作及额度");
                        }
                        room.version++;
                        advance(room);
                    }
                    case "MATCH_SURRENDER" -> {
                        if (!Objects.equals(room.matchId, payload.path("matchId").asText())) {
                            throw fail(409, "HAND_MISMATCH", "场次已经切换");
                        }
                        surrender(room, seat);
                    }
                    case "LEAVE_ROOM" -> {
                        if (room.phase().equals("IN_HAND") || room.phase().equals("WAITING_RECONNECT")
                                || room.phase().equals("HAND_RESULT")) {
                            surrender(room, seat);
                        }
                        room.leaveSeats.add(seat);
                    }
                    default -> throw fail(409, "ILLEGAL_ACTION", "当前阶段未启用此功能");
                }
                room.lastBusiness = clock.instant();
                if (type.equals("LEAVE_ROOM") && !room.phase().equals("IN_HAND")) {
                    room.version++;
                }
                Receipt receipt = new Receipt(command, userId,
                        ack(roomId, requestId, room.version, true, "OK", "操作已接受"), clock.instant());
                receipts.put(key, receipt);
                if (type.equals("LEAVE_ROOM")) {
                    room.leaves.put(seat, receipt);
                    receipt.expires = Instant.MAX;
                }
                connections.send(userId, receipt.ack);
                broadcast(room);
                finishLeaves(room);
            } catch (ApiException error) {
                var rejected = ack(roomId, requestId, room.version, false, error.code(), error.getMessage());
                receipts.put(key, new Receipt(command, userId, rejected, clock.instant()));
                connections.send(userId, rejected);
                sendSnapshot(room, userId, requestId);
            } catch (RuntimeException error) {
                var rejected = ack(roomId, requestId, room.version, false, "ILLEGAL_ACTION", "操作无法执行");
                receipts.put(key, new Receipt(command, userId, rejected, clock.instant()));
                connections.send(userId, rejected);
            }
        }
    }

    // ---- Timers and transitions -------------------------------------------

    private void surrender(Room room, int seat) {
        if (room.engine == null || !List.of("IN_HAND", "HAND_RESULT", "WAITING_RECONNECT").contains(room.phase())) {
            throw fail(409, "ILLEGAL_ACTION", "当前场次已经结束");
        }
        if (!room.surrenderSeats.isEmpty() && !room.surrenderSeats.contains(seat)) {
            throw fail(409, "MATCH_END_PENDING", "正在处理认输，请稍候");
        }
        if (room.surrenderSeats.add(seat)) {
            room.engine.surrender(seat);
            room.reconnectDeadline = null;
            room.version++;
            advance(room);
        }
    }

    private String nextId() {
        return Long.toString(ids.incrementAndGet());
    }

    private void reset(Room room) {
        cancelBot(room);
        room.engine = null;
        room.matchId = null;
        room.handId = null;
        room.persistedHandId = null;
        room.matchEnded = false;
        room.observedHand = 0;
        room.turnId = null;
        room.actionDeadline = null;
        room.nextHandAt = null;
        room.reconnectDeadline = null;
        room.overrideReason = null;
        room.aborted = false;
        room.surrenderSeats.clear();
        room.leaveSeats.clear();
        room.cashOutStacks.clear();
        room.actionViews.clear();
        for (Room.Seat seat : room.seats) {
            if (seat != null) {
                seat.ready = !seat.human();
            }
        }
    }

    private void advance(Room room) {
        GameEngine.State state = room.engine.state();
        String previousTurn = room.turnId;
        cancelBot(room);
        if (room.observedHand != state.handNo()) {
            room.observedHand = state.handNo();
            room.handId = null;
            room.actionViews.clear();
            if (room.matchId != null) {
                room.handId = persistence.startHand(room, state);
            }
        }
        for (var action : state.actions()) {
            if (action.seq() > room.actionViews.size()) {
                room.actionViews.add(map("seq", action.seq(), "seat", action.seat(),
                        "street", action.street(), "actionType", action.actionType(),
                        "raiseTo", action.raiseTo(), "chipsPaid", action.chipsPaid(),
                        "source", action.source(), "createdAt", RoomView.time(clock.instant()),
                        "turnId", previousTurn == null ? UUID.randomUUID().toString() : previousTurn));
                previousTurn = UUID.randomUUID().toString();
            }
        }
        room.turnId = null;
        room.actionDeadline = null;
        if (state.phase().equals("IN_HAND")) {
            room.nextHandAt = null;
            room.turnId = UUID.randomUUID().toString();
            room.actionDeadline = clock.instant().plusSeconds(30);
            Room.Seat seat = room.seats.get(state.actorSeat());
            if (!seat.human()) {
                var ticket = new Room.BotTicket(room.turnId, clock.instant());
                room.bot = ticket;
                var observation = room.engine.observation(seat.seat);
                try {
                    ticket.future = bots.submit(() -> {
                        try {
                            ticket.decision = new BasicMcPolicy().decide(observation,
                                    new java.util.SplittableRandom());
                        } catch (RuntimeException ignored) {
                            // The independent timer supplies a conservative fallback.
                        }
                    });
                } catch (RejectedExecutionException ignored) {
                    // Same fallback path.
                }
            }
        } else if (state.phase().equals("HAND_RESULT")) {
            room.nextHandAt = clock.instant().plusSeconds(5);
        } else {
            room.nextHandAt = null;
        }
        if (state.result() != null && room.matchId != null && room.handId != null
                && !room.handId.equals(room.persistedHandId)) {
            persistence.settleHand(room, state);
            room.persistedHandId = room.handId;
        }
        if (state.phase().equals("MATCH_RESULT") && room.matchId != null && !room.matchEnded) {
            persistence.endMatch(room, state);
            room.matchEnded = true;
        }
    }

    private void cancelBot(Room room) {
        if (room.bot != null && room.bot.future != null) {
            room.bot.future.cancel(true);
            if (room.bot.future instanceof Runnable task) {
                bots.remove(task);
            }
        }
        room.bot = null;
    }

    private boolean humansConnected(Room room) {
        return room.seats.stream().filter(Objects::nonNull).filter(Room.Seat::human)
                .allMatch(seat -> seat.connected);
    }

    private void resume(Room room) {
        if (room.reconnectDeadline != null && clock.instant().isBefore(room.reconnectDeadline)
                && humansConnected(room)) {
            room.reconnectDeadline = null;
            room.engine.nextHand();
            room.version++;
            advance(room);
        }
    }

    void tick() {
        Instant now = clock.instant();
        receipts.entrySet().removeIf(entry -> now.isAfter(entry.getValue().expires));
        for (Room room : rooms.values()) {
            synchronized (room) {
                boolean changed = false;
                if (room.phase().equals("IN_HAND")) {
                    var state = room.engine.state();
                    int seat = state.actorSeat();
                    var ticket = room.bot;
                    if (ticket != null && ticket.turnId.equals(room.turnId)
                            && (!now.isBefore(ticket.deadline)
                                || (ticket.decision != null && !now.isBefore(ticket.earliest)))) {
                        var legal = room.engine.legalActions(seat);
                        String action = legal.types().contains("CHECK") ? "CHECK" : "FOLD";
                        Long amount = null;
                        if (now.isBefore(ticket.deadline) && ticket.decision != null) {
                            action = ticket.decision.actionType();
                            amount = ticket.decision.raiseTo();
                        }
                        try {
                            room.engine.act(seat, action, amount, "BOT");
                        } catch (IllegalArgumentException error) {
                            room.engine.act(seat, legal.types().contains("CHECK") ? "CHECK" : "FOLD",
                                    null, "BOT");
                        }
                        room.version++;
                        advance(room);
                        changed = true;
                    } else if (!now.isBefore(room.actionDeadline)) {
                        var legal = room.engine.legalActions(seat);
                        room.engine.act(seat, legal.types().contains("CHECK") ? "CHECK" : "FOLD",
                                null, "TIMEOUT");
                        room.version++;
                        advance(room);
                        changed = true;
                    }
                } else if (room.phase().equals("HAND_RESULT") && room.nextHandAt != null
                        && !now.isBefore(room.nextHandAt)) {
                    if (humansConnected(room)) {
                        room.engine.nextHand();
                        advance(room);
                    } else {
                        room.nextHandAt = null;
                        room.reconnectDeadline = now.plusSeconds(60);
                    }
                    room.version++;
                    changed = true;
                } else if (room.phase().equals("WAITING_RECONNECT")
                        && !now.isBefore(room.reconnectDeadline)) {
                    var offline = room.seats.stream().filter(Objects::nonNull)
                            .filter(Room.Seat::human).filter(seat -> !seat.connected).toList();
                    room.reconnectDeadline = null;
                    if (offline.size() > 1) {
                        room.aborted = true;
                        room.overrideReason = "DISCONNECT";
                    } else if (!offline.isEmpty()) {
                        room.engine.surrender(offline.get(0).seat);
                        room.surrenderSeats.add(offline.get(0).seat);
                        room.overrideReason = "DISCONNECT";
                        advance(room);
                    } else {
                        room.engine.nextHand();
                        advance(room);
                    }
                    room.version++;
                    changed = true;
                }
                if (changed) {
                    broadcast(room);
                    finishLeaves(room);
                }
                if (Duration.between(room.lastBusiness, now).toMinutes() >= 10
                        && !room.phase().equals("IN_HAND")) {
                    closeRoom(room, "IDLE");
                }
            }
        }
    }

    private void tickSafely() {
        try {
            tick();
        } catch (RuntimeException error) {
            System.err.println("Room timer error: " + error.getClass().getSimpleName());
        }
    }

    private void finishLeaves(Room room) {
        if (room.phase().equals("IN_HAND")) {
            return;
        }
        for (var entry : new ArrayList<>(room.leaves.entrySet())) {
            int seat = entry.getKey();
            var slot = room.seats.get(seat);
            var receipt = entry.getValue();
            if (slot == null) {
                continue;
            }
            if (room.engine != null) {
                room.engine.state().players().stream().filter(player -> player.seat() == seat)
                        .findFirst().ifPresent(player -> room.cashOutStacks.put(seat, player.stack()));
            }
            room.seats.set(seat, null);
            membership.remove(slot.userId);
            room.version++;
            receipt.terminal = event("ROOM_LEFT", receipt.requestId, room.id, room.version,
                    map("reason", room.surrenderSeats.contains(seat) ? "SURRENDER_COMPLETE" : "VOLUNTARY",
                            "releasedSeat", seat));
            receipt.expires = clock.instant().plusSeconds(600);
            connections.send(slot.userId, receipt.terminal);
            room.leaves.remove(seat);
            if (Objects.equals(room.hostSeat, seat)) {
                room.hostSeat = room.seats.stream().filter(Objects::nonNull).filter(Room.Seat::human)
                        .map(s -> s.seat).findFirst().orElse(null);
            }
        }
        if (room.seats.stream().noneMatch(seat -> seat != null && seat.human())) {
            cancelBot(room);
            rooms.remove(room.id, room);
        } else {
            broadcast(room);
        }
    }

    private void leaveNow(Room room, int seat, String reason) {
        Room.Seat slot = room.seats.get(seat);
        if (slot == null) {
            return;
        }
        if (room.engine != null) {
            room.engine.state().players().stream().filter(player -> player.seat() == seat)
                    .findFirst().ifPresent(player -> room.cashOutStacks.put(seat, player.stack()));
        }
        room.seats.set(seat, null);
        membership.remove(slot.userId);
        room.version++;
        connections.send(slot.userId, event("ROOM_LEFT", null, room.id, room.version,
                map("reason", reason, "releasedSeat", seat)));
        if (Objects.equals(room.hostSeat, seat)) {
            room.hostSeat = room.seats.stream().filter(Objects::nonNull).filter(Room.Seat::human)
                    .map(s -> s.seat).findFirst().orElse(null);
        }
        if (room.seats.stream().noneMatch(seatView -> seatView != null && seatView.human())) {
            cancelBot(room);
            rooms.remove(room.id, room);
        } else {
            broadcast(room);
        }
    }

    private void closeRoom(Room room, String reason) {
        if (room.matchId != null && !room.matchEnded && !"SERVER_SHUTDOWN".equals(reason)) {
            persistence.abortMatch(room, "ALL_LEFT");
            room.matchEnded = true;
        }
        for (Room.Seat seat : room.seats) {
            if (seat != null && seat.human()) {
                connections.send(seat.userId, event("ROOM_CLOSED", null, room.id, room.version,
                        map("reason", reason)));
                membership.remove(seat.userId);
            }
        }
        cancelBot(room);
        rooms.remove(room.id, room);
    }

    private void broadcast(Room room) {
        for (Room.Seat seat : room.seats) {
            if (seat != null && seat.human()) {
                sendSnapshot(room, seat.userId, null);
            }
        }
    }

    private void sendSnapshot(Room room, long userId, String requestId) {
        connections.send(userId, event("ROOM_SNAPSHOT", requestId, room.id, room.version,
                RoomView.snapshot(room, userId, clock.instant())));
    }

    // ---- Wire helpers ------------------------------------------------------

    private Map<String, Object> event(String type, String requestId, String roomId, Long version, Object data) {
        return map("protocolVersion", "1.0", "type", type, "requestId", requestId,
                "roomId", roomId, "stateVersion", version, "serverTime", RoomView.time(clock.instant()),
                "data", data);
    }

    private Map<String, Object> ack(String roomId, String requestId, Long version, boolean ok,
                                    String code, String message) {
        return event("COMMAND_ACK", requestId, roomId, version,
                map("status", ok ? "ACCEPTED" : "REJECTED", "code", code, "message", message,
                        "acceptedVersion", ok ? version : null));
    }

    private void sendError(long userId, String code, String message) {
        connections.send(userId, event("ERROR", null, null, null,
                map("code", code, "message", message, "traceId", UUID.randomUUID().toString())));
    }

    private Room room(String roomId) {
        Room room = rooms.get(roomId);
        if (room == null) {
            throw fail(404, "ROOM_NOT_FOUND", "房间不存在");
        }
        return room;
    }

    private int member(Room room, long userId) {
        int seat = room.seatOf(userId);
        if (seat < 0) {
            throw fail(403, "FORBIDDEN", "没有该房间的访问权限");
        }
        return seat;
    }

    private Room findCode(String code) {
        return rooms.values().stream().filter(room -> room.code.equals(code)).findFirst().orElse(null);
    }

    private void occupy(Room room, long userId, String nickname, String avatarId) {
        for (int seat = 0; seat < room.capacity; seat++) {
            if (room.seats.get(seat) == null) {
                Room.Seat slot = new Room.Seat(seat, userId, nickname, avatarId);
                slot.connected = connections.connected(userId);
                room.seats.set(seat, slot);
                membership.put(userId, room.id);
                return;
            }
        }
        throw fail(409, "ROOM_FULL", "房间已满");
    }

    private void validate(JsonNode command) {
        String type = Wire.text(command, "type");
        Wire.uuid(command, "requestId");
        if (!Wire.text(command, "protocolVersion").equals("1.0")) {
            throw Wire.invalid("协议版本错误");
        }
        Set<String> keys = new HashSet<>(Set.of("protocolVersion", "type", "requestId", "payload"));
        if (!type.equals("PING")) {
            keys.add("roomId");
            Wire.uuid(command, "roomId");
        }
        if (!List.of("PING", "SNAPSHOT_REQUEST").contains(type)) {
            keys.add("expectedVersion");
            Wire.integer(command, "expectedVersion");
        }
        if (type.equals("GAME_ACTION")) {
            keys.add("handId");
            keys.add("turnId");
            dbId(command, "handId");
            Wire.uuid(command, "turnId");
        }
        Wire.fields(command, keys, Set.of());
        JsonNode payload = command.path("payload");
        switch (type) {
            case "READY_MATCH" -> {
                Wire.fields(payload, Set.of("ready"), Set.of());
                if (!payload.path("ready").isBoolean()) {
                    throw Wire.invalid("ready");
                }
            }
            case "START_MATCH", "LEAVE_ROOM", "SNAPSHOT_REQUEST" -> Wire.fields(payload, Set.of(), Set.of());
            case "MATCH_SURRENDER" -> {
                Wire.fields(payload, Set.of("matchId"), Set.of());
                dbId(payload, "matchId");
            }
            case "PING" -> {
                Wire.fields(payload, Set.of("clientTime"), Set.of());
                String time = Wire.text(payload, "clientTime");
                if (!time.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z")) {
                    throw Wire.invalid("clientTime");
                }
                Instant.parse(time);
            }
            case "GAME_ACTION" -> {
                String action = Wire.text(payload, "actionType");
                if (List.of("BET", "RAISE").contains(action)) {
                    Wire.fields(payload, Set.of("actionType", "raiseTo"), Set.of());
                    Wire.integer(payload, "raiseTo");
                } else {
                    Wire.fields(payload, Set.of("actionType"), Set.of());
                    if (!List.of("FOLD", "CHECK", "CALL", "ALL_IN").contains(action)) {
                        throw Wire.invalid("actionType");
                    }
                }
            }
            default -> throw Wire.invalid("type");
        }
    }

    private void dbId(JsonNode node, String key) {
        if (!Wire.text(node, key).matches("[1-9][0-9]{0,18}")) {
            throw Wire.invalid(key);
        }
    }

    private static ApiException fail(int status, String code, String message) {
        return new ApiException(status, code, message);
    }

    @PreDestroy
    void shutdown() {
        scheduler.shutdownNow();
        bots.shutdownNow();
        for (Room room : rooms.values()) {
            synchronized (room) {
                closeRoom(room, "SERVER_SHUTDOWN");
            }
        }
    }
}
