package com.course.holdem.room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/holdem_course_test"
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8"
})
@ActiveProfiles("formal")
class RoomFlowTest {
    @DynamicPropertySource
    static void databasePassword(DynamicPropertyRegistry registry) {
        com.course.holdem.TestDb.registerPassword(registry);
    }

    @LocalServerPort
    int port;

    @Autowired
    ObjectMapper mapper;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM app_user");
        jdbc.update("DELETE FROM hand_action");
        jdbc.update("DELETE FROM game_hand");
        jdbc.update("DELETE FROM match_player");
        jdbc.update("DELETE FROM game_match");
        jdbc.update("DELETE FROM deck_template WHERE owner_user_id IS NOT NULL");
    }

    @Test
    void two_humans_can_create_join_play_and_leave() throws Exception {
        Client alice = new Client();
        Client bob = new Client();
        alice.signup("alice_1", "爱丽丝");
        bob.signup("bob_1", "椴嶅媰");

        JsonNode created = alice.post("/api/v1/rooms", Map.of("name", "双人桌",
                "mode", "HUMAN_VS_HUMAN", "visibility", "PUBLIC",
                "deckTemplateId", "101", "tableCapacity", 2));
        String roomId = created.path("data").path("roomId").asText();
        String code = created.path("data").path("roomCode").asText();
        assertTrue(roomId.length() > 0);

        JsonNode lobby = bob.get("/api/v1/rooms?page=1&pageSize=20");
        assertEquals(1, lobby.path("data").path("total").asInt());

        JsonNode joined = bob.post("/api/v1/rooms/join", Map.of("roomCode", code));
        assertEquals(roomId, joined.path("data").path("roomId").asText());

        JsonNode outsiderError = bob.post("/api/v1/rooms", Map.of("name", "第二张桌",
                "mode", "HUMAN_VS_HUMAN", "visibility", "PUBLIC",
                "deckTemplateId", "101", "tableCapacity", 2));
        assertEquals("ALREADY_IN_ROOM", outsiderError.path("code").asText());

        Table aliceTable = new Table(alice, roomId);
        Table bobTable = new Table(bob, roomId);
        aliceTable.connect();
        bobTable.connect();
        aliceTable.ready();
        bobTable.ready();

        long deadline = System.currentTimeMillis() + 25_000;
        int hands = 0;
        while (System.currentTimeMillis() < deadline && hands < 2) {
            aliceTable.pump();
            bobTable.pump();
            if (aliceTable.phaseIs("IN_HAND") && bobTable.phaseIs("IN_HAND")) {
                aliceTable.actIfMyTurn();
                bobTable.actIfMyTurn();
                JsonNode snapshot = aliceTable.latest;
                long total = 0;
                for (JsonNode seat : snapshot.path("seats")) {
                    if (!seat.isNull()) {
                        total += seat.path("stack").asLong();
                    }
                }
                total += snapshot.path("potTotal").asLong();
                assertEquals(2000, total, "chip conservation");
            }
            hands = Math.max(aliceTable.hands, bobTable.hands);
            Thread.sleep(20);
        }
        assertTrue(hands >= 1, "at least one hand should settle");

        aliceTable.sendLeave();
        long leaveDeadline = System.currentTimeMillis() + 5_000;
        boolean left = false;
        while (System.currentTimeMillis() < leaveDeadline && !left) {
            left = aliceTable.await("ROOM_LEFT", 200);
        }
        assertTrue(left, "leave should be acknowledged");

        String matchId = aliceTable.latest.path("matchId").asText();
        String handId = aliceTable.lastHandId;
        JsonNode matches = alice.get("/api/v1/history/matches");
        assertEquals(1, matches.path("data").path("total").asInt());
        JsonNode detail = alice.get("/api/v1/history/matches/" + matchId).path("data");
        assertEquals(2, detail.path("participants").size());
        assertTrue(detail.path("hands").size() >= 1);
        assertEquals("FORFEITED", detail.path("summary").path("status").asText());
        assertEquals("SURRENDER", detail.path("summary").path("endReason").asText());
        JsonNode hand = alice.get("/api/v1/history/hands/" + handId).path("data");
        assertTrue(hand.path("result").isObject());
        assertTrue(hand.path("actions").size() >= 2);
        assertEquals(2, hand.path("result").path("seatResults").size());
    }

    @Test
    void surrender_records_forfeited_match_and_stats() throws Exception {
        Client alice = new Client();
        alice.signup("alice_3", "爱丽丝");
        JsonNode botRoom = alice.post("/api/v1/rooms", Map.of("name", "认输桌",
                "mode", "HUMAN_VS_BOT", "visibility", "PRIVATE",
                "deckTemplateId", "101", "tableCapacity", 2));
        String roomId = botRoom.path("data").path("roomId").asText();
        Table table = new Table(alice, roomId);
        table.connect();
        table.ready();

        long inHandDeadline = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < inHandDeadline && !table.phaseIs("IN_HAND")) {
            table.pump();
            Thread.sleep(20);
        }
        assertTrue(table.phaseIs("IN_HAND"), "bot match should start");
        String matchId = table.latest.path("matchId").asText();
        table.send(Map.of("protocolVersion", "1.0", "type", "MATCH_SURRENDER",
                "requestId", java.util.UUID.randomUUID().toString(),
                "roomId", roomId, "expectedVersion", table.latest.path("stateVersion").asLong(),
                "payload", Map.of("matchId", matchId)));

        long endDeadline = System.currentTimeMillis() + 15_000;
        while (System.currentTimeMillis() < endDeadline && !table.phaseIs("MATCH_RESULT")) {
            table.pump();
            Thread.sleep(20);
        }
        assertTrue(table.phaseIs("MATCH_RESULT"), "surrender should end the match");

        JsonNode historyItem = alice.get("/api/v1/history/matches").path("data").path("items").get(0);
        assertEquals("FORFEITED", historyItem.path("status").asText());
        assertEquals("SURRENDER", historyItem.path("endReason").asText());
        JsonNode me = alice.get("/api/v1/me").path("data");
        JsonNode botStats = me.path("statsByMode").get(1);
        assertEquals("HUMAN_VS_BOT", botStats.path("mode").asText());
        assertEquals(1, botStats.path("played").asLong());
        assertEquals(1, botStats.path("losses").asLong());
        assertEquals(0, botStats.path("points").asLong());
    }

    @Test
    void unauthenticated_socket_is_rejected_and_bot_room_auto_prepares() throws Exception {
        Client alice = new Client();
        alice.signup("alice_2", "爱丽丝");
        JsonNode botRoom = alice.post("/api/v1/rooms", Map.of("name", "人机练习",
                "mode", "HUMAN_VS_BOT", "visibility", "PUBLIC",
                "deckTemplateId", "101", "tableCapacity", 2));
        String roomId = botRoom.path("data").path("roomId").asText();
        JsonNode snapshot = alice.get("/api/v1/rooms/" + roomId).path("data");
        assertEquals("WAITING_READY", snapshot.path("phase").asText());
        assertEquals("BOT", snapshot.path("seats").get(1).path("participantType").asText());
        assertTrue(snapshot.path("seats").get(1).path("ready").asBoolean());

        HttpClient anonymous = HttpClient.newHttpClient();
        boolean rejected = false;
        try {
            anonymous.newWebSocketBuilder()
                    .header("Origin", "http://localhost:8080")
                    .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws/game"), new NoopListener())
                    .join();
        } catch (Exception expected) {
            rejected = true;
        }
        assertTrue(rejected, "unauthenticated handshake must fail");
    }

    /** Minimal HTTP client with its own cookie jar. */
    private final class Client {
        final CookieManager cookies = new CookieManager();
        final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();
        String csrf;

        void signup(String username, String nickname) throws Exception {
            JsonNode token = get("/api/v1/auth/csrf").path("data");
            csrf = token.path("token").asText();
            JsonNode registered = post("/api/v1/auth/register", Map.of("username", username,
                    "password", "DemoPass17", "nickname", nickname, "avatarId", "avatar-01"));
            assertTrue(registered.path("code").asText().equals("OK"));
            csrf = get("/api/v1/auth/csrf").path("data").path("token").asText();
            JsonNode login = post("/api/v1/auth/login", Map.of("username", username,
                    "password", "DemoPass17"));
            assertTrue(login.path("code").asText().equals("OK"));
            csrf = get("/api/v1/auth/csrf").path("data").path("token").asText();
        }

        JsonNode get(String path) throws Exception {
            HttpRequest request = HttpRequest.newBuilder(URI.create(base() + path)).GET().build();
            return mapper.readTree(http.send(request, HttpResponse.BodyHandlers.ofString()).body());
        }

        JsonNode post(String path, Object body) throws Exception {
            HttpRequest request = HttpRequest.newBuilder(URI.create(base() + path))
                    .header("Content-Type", "application/json")
                    .header("X-CSRF-TOKEN", csrf)
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body),
                            StandardCharsets.UTF_8))
                    .build();
            return mapper.readTree(http.send(request, HttpResponse.BodyHandlers.ofString()).body());
        }

        String cookieHeader() {
            return cookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> cookie.getName().equals("JSESSIONID"))
                    .map(cookie -> cookie.getName() + "=" + cookie.getValue())
                    .findFirst().orElse("");
        }

        String base() {
            return "http://127.0.0.1:" + port;
        }
    }

    /** One player's socket plus last snapshot and simple action driver. */
    private final class Table implements WebSocket.Listener {
        final Client client;
        final String roomId;
        final LinkedBlockingQueue<JsonNode> inbox = new LinkedBlockingQueue<>();
        final java.util.Set<String> actedTurns = new java.util.HashSet<>();
        WebSocket socket;
        volatile JsonNode latest;
        volatile int hands;
        String lastHandId = "";
        boolean readySent;
        boolean startSent;
        int received;

        Table(Client client, String roomId) {
            this.client = client;
            this.roomId = roomId;
        }

        void connect() {
            socket = client.http.newWebSocketBuilder()
                    .header("Cookie", client.cookieHeader())
                    .header("Origin", "http://localhost:8080")
                    .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws/game"), this).join();
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        final StringBuilder pending = new StringBuilder();

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            pending.append(data);
            if (last) {
                try {
                    JsonNode message = mapper.readTree(pending.toString());
                    if ("ROOM_SNAPSHOT".equals(message.path("type").asText())) {
                        latest = message.path("data");
                    }
                    inbox.add(message);
                } catch (Exception ignored) {
                    // The test only needs well-formed frames.
                }
                pending.setLength(0);
            }
            webSocket.request(1);
            return java.util.concurrent.CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            // Transport failures surface as missing snapshots and fail the test assertions.
        }

        void pump() {
            JsonNode message;
            while ((message = inbox.poll()) != null) {
                String type = message.path("type").asText();
                if (type.equals("ROOM_SNAPSHOT")) {
                    JsonNode data = message.path("data");
                    if (data.path("phase").asText().equals("HAND_RESULT")) {
                        String handId = data.path("handId").asText("");
                        if (!handId.equals(lastHandId)) {
                            lastHandId = handId;
                            hands++;
                        }
                    }
                    if (data.path("phase").asText().equals("WAITING_READY")) {
                        if (!readySent) {
                            readySent = true;
                            send(Map.of("protocolVersion", "1.0", "type", "READY_MATCH",
                                    "requestId", java.util.UUID.randomUUID().toString(),
                                    "roomId", roomId,
                                    "expectedVersion", data.path("stateVersion").asLong(),
                                    "payload", Map.of("ready", true)));
                        }
                        if (data.path("canStartMatch").asBoolean() && !startSent) {
                            startSent = true;
                            send(Map.of("protocolVersion", "1.0", "type", "START_MATCH",
                                    "requestId", java.util.UUID.randomUUID().toString(),
                                    "roomId", roomId,
                                    "expectedVersion", data.path("stateVersion").asLong(),
                                    "payload", Map.of()));
                        }
                    }
                } else if (type.equals("COMMAND_ACK")
                        && message.path("data").path("status").asText().equals("REJECTED")) {
                    readySent = false;
                    startSent = false;
                    actedTurns.clear();
                }
            }
        }

        boolean phaseIs(String phase) {
            return latest != null && phase.equals(latest.path("phase").asText());
        }

        void ready() {
            readySent = true;
            JsonNode snapshot = awaitSnapshot();
            send(Map.of("protocolVersion", "1.0", "type", "READY_MATCH",
                    "requestId", java.util.UUID.randomUUID().toString(),
                    "roomId", roomId, "expectedVersion", snapshot.path("stateVersion").asLong(),
                    "payload", Map.of("ready", true)));
        }

        void actIfMyTurn() {
            JsonNode snapshot = latest;
            if (snapshot == null || !snapshot.path("phase").asText().equals("IN_HAND")) {
                return;
            }
            if (snapshot.path("actorSeat").asInt(-1) != snapshot.path("selfSeat").asInt()) {
                return;
            }
            String turn = snapshot.path("handId").asText() + "/" + snapshot.path("turnId").asText();
            if (!actedTurns.add(turn)) {
                return;
            }
            JsonNode legal = snapshot.path("legalActions").path("types");
            String action = "CHECK";
            for (JsonNode type : legal) {
                if (type.asText().equals("CHECK")) {
                    action = "CHECK";
                    break;
                }
                if (type.asText().equals("CALL")) {
                    action = "CALL";
                }
            }
            send(Map.of("protocolVersion", "1.0", "type", "GAME_ACTION",
                    "requestId", java.util.UUID.randomUUID().toString(),
                    "roomId", roomId, "expectedVersion", snapshot.path("stateVersion").asLong(),
                    "handId", snapshot.path("handId").asText(),
                    "turnId", snapshot.path("turnId").asText(),
                    "payload", Map.of("actionType", action)));
        }

        void sendLeave() {
            if (latest == null) {
                return;
            }
            send(Map.of("protocolVersion", "1.0", "type", "LEAVE_ROOM",
                    "requestId", java.util.UUID.randomUUID().toString(),
                    "roomId", roomId, "expectedVersion", latest.path("stateVersion").asLong(),
                    "payload", Map.of()));
        }

        void send(Object command) {
            try {
                socket.sendText(mapper.writeValueAsString(command), true);
            } catch (Exception failure) {
                throw new AssertionError(failure);
            }
        }

        JsonNode awaitSnapshot() {
            long deadline = System.currentTimeMillis() + 10_000;
            while (System.currentTimeMillis() < deadline) {
                if (latest != null) {
                    return latest;
                }
                pump();
                try {
                    Thread.sleep(20);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
            throw new AssertionError("no snapshot");
        }

        boolean await(String type, long millis) {
            long deadline = System.currentTimeMillis() + millis;
            while (System.currentTimeMillis() < deadline) {
                JsonNode message = inbox.poll();
                if (message != null && type.equals(message.path("type").asText())) {
                    return true;
                }
                try {
                    Thread.sleep(20);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
            return false;
        }
    }

    private static final class NoopListener implements WebSocket.Listener { }
}

