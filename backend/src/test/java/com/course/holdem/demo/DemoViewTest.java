package com.course.holdem.demo;

import com.course.holdem.game.engine.GameEngine;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DemoViewTest {
    private final Instant now = Instant.parse("2026-10-18T00:00:00Z");
    private final DemoIdentity self = new DemoIdentity("101", "甲");
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void an_all_in_player_remains_active_until_the_hand_is_settled() {
        DemoRoom room = startedRoom();
        room.engine.act(0, "ALL_IN", null, "HUMAN");
        assertEquals("IN_HAND", room.engine.state().phase());
        JsonNode seat = snapshot(room).path("seats").get(0);
        assertEquals(0, seat.path("stack").asLong());
        assertTrue(seat.path("allIn").asBoolean());
        assertTrue(seat.path("inHand").asBoolean());
        assertEquals("ACTIVE", seat.path("participantStatus").asText());
        assertTrue(snapshot(room).path("seats").get(1).path("holeCards").isNull());
    }

    @Test void a_zero_stack_player_is_eliminated_after_the_all_in_is_settled() {
        DemoRoom room = startedRoom();
        room.engine.act(0, "ALL_IN", null, "HUMAN");
        room.engine.act(1, "CALL", null, "HUMAN");
        assertEquals("MATCH_RESULT", room.engine.state().phase());
        int bustedSeat = room.engine.state().players().stream().filter(player -> player.stack() == 0)
                .findFirst().orElseThrow().seat();
        JsonNode seat = snapshot(room).path("seats").get(bustedSeat);
        assertEquals("ELIMINATED", seat.path("participantStatus").asText());
        assertFalse(snapshot(room).path("result").isNull());
    }

    @Test void surrender_status_takes_priority_for_a_player_already_all_in() {
        DemoRoom room = startedRoom();
        room.engine.act(0, "ALL_IN", null, "HUMAN");
        room.engine.surrender(0);
        room.surrenderSeats.add(0);
        assertEquals("IN_HAND", room.engine.state().phase());
        assertEquals("SURRENDERED", snapshot(room).path("seats").get(0).path("participantStatus").asText());
    }

    private DemoRoom startedRoom() {
        DemoRoom room = new DemoRoom("123456", "状态测试", "HUMAN_VS_HUMAN", now);
        room.slots.set(0, new DemoRoom.Slot(0, self));
        room.slots.set(1, new DemoRoom.Slot(1, new DemoIdentity("102", "乙")));
        room.hostSeat = 0; room.matchId = "201"; room.handId = "202";
        room.turnId = UUID.randomUUID().toString(); room.actionDeadline = now.plusSeconds(30);
        room.engine = new GameEngine(List.of(new GameEngine.PlayerSpec(0, "甲", false),
                new GameEngine.PlayerSpec(1, "乙", false)), new Random(8));
        room.engine.startMatch(0);
        return room;
    }

    private JsonNode snapshot(DemoRoom room) { return mapper.valueToTree(DemoView.snapshot(room, self, now)); }
}
