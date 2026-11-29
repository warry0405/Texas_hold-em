package com.course.holdem.demo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Timer boundaries are driven by a clock and explicit tick, without sleeping or opening a server. */
class DemoRoomServiceTest {
    final ObjectMapper mapper = new ObjectMapper();
    MutableClock clock;
    DemoRoomService service;
    DemoIdentity a, b;
    Socket sa, sb;
    String roomId;

    @BeforeEach void setup() throws Exception {
        clock = new MutableClock(Instant.parse("2026-10-18T00:00:00Z"));
        service = new DemoRoomService(mapper, clock);
        // Production schedules tick every 250 ms. Tests invoke that same entry point themselves.
        ((ScheduledExecutorService) ReflectionTestUtils.getField(service, "scheduler")).shutdownNow();
        a = service.newIdentity("甲"); b = service.newIdentity("乙");
        var room = service.create(a, "计时测试", "HUMAN_VS_HUMAN");
        roomId = (String) room.get("roomId");
        service.join(b, (String) room.get("roomCode"));
        sa = new Socket(); sb = new Socket();
        service.connected(a, sa.session); service.connected(b, sb.session);
    }

    @AfterEach void teardown() { service.shutdown(); }

    @Test void facing_a_bet_times_out_as_fold_at_thirty_seconds() throws Exception {
        start();
        JsonNode before = view(a);
        int actor = before.path("actorSeat").asInt();
        clock.advance(Duration.ofMillis(29_999)); service.tick();
        assertEquals(before.path("turnId"), view(a).path("turnId"));
        clock.advance(Duration.ofMillis(1)); service.tick();
        JsonNode after = view(a);
        assertEquals("HAND_RESULT", after.path("phase").asText());
        JsonNode action = after.path("actions").get(0);
        assertEquals(actor, action.path("seat").asInt());
        assertEquals("FOLD", action.path("actionType").asText());
        assertEquals("TIMEOUT", action.path("source").asText());
        assertEquals(2000, totalStacks(after));
    }

    @Test void a_free_action_times_out_as_check_and_advances_to_flop() throws Exception {
        start();
        play("CALL"); // The small blind calls; the big blind retains its free option.
        JsonNode before = view(a);
        assertEquals(0, before.path("currentBet").asLong() - before.path("seats").get(before.path("actorSeat").asInt()).path("streetBet").asLong());
        clock.advance(Duration.ofSeconds(30)); service.tick();
        JsonNode after = view(a);
        assertEquals("IN_HAND", after.path("phase").asText());
        assertEquals("FLOP", after.path("street").asText());
        JsonNode action = after.path("actions").get(1);
        assertEquals("CHECK", action.path("actionType").asText());
        assertEquals("TIMEOUT", action.path("source").asText());
        assertEquals(3, after.path("board").size());
        assertEquals(2000, totalStacks(after) + after.path("potTotal").asInt());
    }

    @Test void terminal_leave_replays_room_left_without_reentering_the_previous_room() throws Exception {
        var leave = command(a, "LEAVE_ROOM", Map.of());
        receive(a, sa, leave);
        JsonNode original = sa.event("ROOM_LEFT", (String) leave.get("requestId"));
        assertNull(a.currentRoomId);
        var fresh = service.create(a, "新的房间", "HUMAN_VS_HUMAN");
        String freshRoomId = (String) fresh.get("roomId");
        long version = service.snapshot(b, roomId).get("stateVersion") instanceof Number n ? n.longValue() : -1;
        sa.messages.clear();
        service.receive(a, sa.session, mapper.writeValueAsString(leave));
        assertEquals(original, sa.event("ROOM_LEFT", (String) leave.get("requestId")));
        assertEquals("ACCEPTED", sa.event("COMMAND_ACK", (String) leave.get("requestId")).path("data").path("status").asText());
        assertEquals(freshRoomId, a.currentRoomId);
        assertEquals(version, ((Number) service.snapshot(b, roomId).get("stateVersion")).longValue());
        assertTrue(sa.messages.stream().noneMatch(message -> "ROOM_SNAPSHOT".equals(message.path("type").asText())));
        assertEquals("WAITING_PLAYERS", service.snapshot(a, freshRoomId).get("phase"));
    }

    @Test void the_old_socket_close_callback_cannot_disconnect_its_replacement() throws Exception {
        Socket replacement = new Socket();
        service.connected(a, replacement.session);
        verify(sa.session).close(argThat(status -> status.getCode() == 4001));
        service.disconnected(a, sa.session);
        JsonNode afterOldClose = view(a);
        int seat = afterOldClose.path("selfSeat").asInt();
        assertTrue(afterOldClose.path("seats").get(seat).path("connected").asBoolean());
        service.disconnected(a, replacement.session);
        assertFalse(view(a).path("seats").get(seat).path("connected").asBoolean());
    }

    @Test void a_finished_hand_stays_visible_for_five_seconds_then_starts_the_next_hand() throws Exception {
        start(); play("FOLD");
        JsonNode result = view(a);
        assertEquals("HAND_RESULT", result.path("phase").asText());
        assertEquals(clock.instant().plusSeconds(5).toString().replace("Z", ".000Z"), result.path("nextHandAt").asText());
        clock.advance(Duration.ofMillis(4_999)); service.tick();
        assertEquals("HAND_RESULT", view(a).path("phase").asText());
        clock.advance(Duration.ofMillis(1)); service.tick();
        JsonNode next = view(a);
        assertEquals("IN_HAND", next.path("phase").asText());
        assertEquals(2, next.path("handNo").asInt());
        assertNotEquals(result.path("handId"), next.path("handId"));
        assertTrue(next.path("result").isNull());
        assertEquals(0, next.path("actions").size());
    }

    @Test void disconnected_player_gets_one_fixed_sixty_second_window_after_result_display() throws Exception {
        start(); play("FOLD"); service.disconnected(b, sb.session);
        clock.advance(Duration.ofSeconds(5)); service.tick();
        JsonNode waiting = view(a);
        assertEquals("WAITING_RECONNECT", waiting.path("phase").asText());
        String deadline = waiting.path("reconnectDeadlineAt").asText();
        assertEquals(clock.instant().plusSeconds(60), Instant.parse(deadline));
        clock.advance(Duration.ofSeconds(20)); service.tick();
        var ping = Map.of("protocolVersion", "1.0", "type", "PING", "requestId", UUID.randomUUID().toString(),
                "payload", Map.of("clientTime", DemoView.time(clock.instant())));
        service.receive(a, sa.session, mapper.writeValueAsString(ping));
        Socket replacement = new Socket(); service.connected(a, replacement.session);
        assertEquals(deadline, view(a).path("reconnectDeadlineAt").asText());
        clock.advance(Duration.ofSeconds(39)); service.tick();
        assertEquals("WAITING_RECONNECT", view(a).path("phase").asText());
        clock.advance(Duration.ofSeconds(1)); service.tick();
        JsonNode finished = view(a);
        assertEquals("MATCH_RESULT", finished.path("phase").asText());
        assertEquals("DISCONNECT", finished.path("matchResult").path("endReason").asText());
        assertEquals("FORFEITED", finished.path("matchResult").path("status").asText());
        assertEquals(finished.path("selfSeat"), finished.path("matchResult").path("winnerSeats").get(0));
    }

    @Test void result_phase_leaving_preserves_chips_as_cash_out_until_the_match_is_reset() throws Exception {
        start(); play("FOLD");
        JsonNode before = view(a);
        int leavingSeat = before.path("selfSeat").asInt();
        long leavingStack = before.path("seats").get(leavingSeat).path("stack").asLong();
        assertTrue(leavingStack > 0);
        receive(a, sa, command(a, "LEAVE_ROOM", Map.of()));
        assertNull(a.currentRoomId);
        JsonNode remaining = view(b);
        assertTrue(remaining.path("seats").get(leavingSeat).isNull());
        assertEquals(leavingStack, remaining.path("cashOutTotal").asLong());
        assertEquals(remaining.path("matchInitialTotal").asLong(), totalStacks(remaining)
                + remaining.path("potTotal").asLong() + remaining.path("cashOutTotal").asLong());
        JsonNode departedStanding = null;
        for (JsonNode standing : remaining.path("matchResult").path("standings")) {
            if (standing.path("seat").asInt() == leavingSeat) departedStanding = standing;
        }
        assertNotNull(departedStanding);
        assertEquals(0, departedStanding.path("currentStack").asLong());
        assertEquals(leavingStack, departedStanding.path("cashOutStack").asLong());
        receive(b, sb, command(b, "READY_MATCH", Map.of("ready", true)));
        JsonNode reset = view(b);
        assertEquals(0, reset.path("cashOutTotal").asLong());
        assertEquals(0, reset.path("matchInitialTotal").asLong());
        assertTrue(reset.path("matchResult").isNull());
    }

    private void start() throws Exception {
        receive(a, sa, command(a, "READY_MATCH", Map.of("ready", true)));
        receive(b, sb, command(b, "READY_MATCH", Map.of("ready", true)));
        receive(a, sa, command(a, "START_MATCH", Map.of()));
        assertEquals("IN_HAND", view(a).path("phase").asText());
    }

    private void play(String action) throws Exception {
        JsonNode snapshot = view(a);
        DemoIdentity actor = snapshot.path("actorSeat").asInt() == snapshot.path("selfSeat").asInt() ? a : b;
        var command = command(actor, "GAME_ACTION", Map.of("actionType", action));
        command.put("handId", snapshot.path("handId").asText());
        command.put("turnId", snapshot.path("turnId").asText());
        receive(actor, actor == a ? sa : sb, command);
    }

    private Map<String, Object> command(DemoIdentity who, String type, Object payload) {
        return new LinkedHashMap<>(Map.of("protocolVersion", "1.0", "type", type, "requestId", UUID.randomUUID().toString(),
                "roomId", roomId, "expectedVersion", service.snapshot(who, roomId).get("stateVersion"), "payload", payload));
    }

    private void receive(DemoIdentity who, Socket socket, Map<String, Object> command) throws Exception {
        service.receive(who, socket.session, mapper.writeValueAsString(command));
        JsonNode ack = socket.event("COMMAND_ACK", (String) command.get("requestId"));
        assertEquals("ACCEPTED", ack.path("data").path("status").asText(), ack.toString());
    }

    private JsonNode view(DemoIdentity who) { return mapper.valueToTree(service.snapshot(who, roomId)); }
    private int totalStacks(JsonNode snapshot) {
        int total = 0;
        for (JsonNode seat : snapshot.path("seats")) if (!seat.isNull()) total += seat.path("stack").asInt();
        return total;
    }

    final class Socket {
        final WebSocketSession session = mock(WebSocketSession.class);
        final List<JsonNode> messages = new ArrayList<>();
        Socket() throws Exception {
            when(session.getId()).thenReturn(UUID.randomUUID().toString());
            when(session.isOpen()).thenReturn(true);
            doAnswer(invocation -> {
                TextMessage message = invocation.getArgument(0);
                messages.add(mapper.readTree(message.getPayload())); return null;
            }).when(session).sendMessage(any(TextMessage.class));
        }
        JsonNode event(String type, String requestId) {
            return messages.stream().filter(message -> type.equals(message.path("type").asText())
                    && requestId.equals(message.path("requestId").asText())).reduce((first, last) -> last)
                    .orElseThrow(() -> new AssertionError("Missing event " + type + ": " + messages));
        }
    }

    static final class MutableClock extends Clock {
        private Instant instant;
        MutableClock(Instant instant) { this.instant = instant; }
        void advance(Duration duration) { instant = instant.plus(duration); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { if (!ZoneOffset.UTC.equals(zone)) throw new IllegalArgumentException("UTC test clock"); return this; }
        @Override public Instant instant() { return instant; }
    }
}
