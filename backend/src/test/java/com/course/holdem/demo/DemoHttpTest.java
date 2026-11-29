package com.course.holdem.demo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("demo")
class DemoHttpTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper mapper;

    HttpClient client() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
                .connectTimeout(Duration.ofSeconds(5)).build();
    }

    HttpResponse<String> request(HttpClient client, String method, String path, Object body, String origin) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(5));
        if (origin != null) builder.header("Origin", origin);
        builder.header("Content-Type", "application/json");
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    JsonNode data(HttpClient client, String method, String path, Object body) throws Exception {
        var response = request(client, method, "/api/demo/v1" + path, body, "http://localhost:8080");
        assertTrue(response.statusCode() == 200 || response.statusCode() == 201, response.body());
        return mapper.readTree(response.body()).path("data");
    }

    HttpClient identity(String name) throws Exception {
        var client = client();
        assertTrue(data(client, "POST", "/session", Map.of("nickname", name)).path("userId").asText().matches("[1-9][0-9]*"));
        return client;
    }

    @Test void anonymous_and_cross_origin_requests_cannot_operate_rooms() throws Exception {
        assertEquals(401, request(client(), "GET", "/api/demo/v1/session", null, null).statusCode());
        var badOrigin = request(client(), "POST", "/api/demo/v1/session", Map.of("nickname", "甲"), "https://evil.example");
        assertEquals(403, badOrigin.statusCode());
        assertEquals("FORBIDDEN", mapper.readTree(badOrigin.body()).path("code").asText());
        var invalid = request(client(), "POST", "/api/demo/v1/session", Map.of("nickname", "   "), "http://localhost:8080");
        assertEquals(400, invalid.statusCode());
        assertEquals(404, request(client(), "GET", "/api/v1/me", null, null).statusCode());
        var capabilities = data(client(), "GET", "/capabilities", null);
        assertEquals("LOCAL_DEMO", capabilities.path("scope").asText());
        assertFalse(capabilities.path("persistence").asBoolean());
        assertEquals(2, capabilities.path("supportedTableCapacities").get(0).asInt());
    }

    @Test void a_session_cannot_create_two_rooms_and_outsiders_cannot_read_private_state() throws Exception {
        var owner = identity("测试甲");
        var room = data(owner, "POST", "/rooms", Map.of("name", "测试桌", "mode", "HUMAN_VS_BOT", "tableCapacity", 2));
        var snapshot = data(owner, "GET", "/rooms/" + room.path("roomId").asText(), null);
        assertEquals("WAITING_READY", snapshot.path("phase").asText());
        assertEquals(2, snapshot.path("seats").size());
        assertTrue(snapshot.path("seats").get(1).path("ready").asBoolean());
        var duplicate = request(owner, "POST", "/api/demo/v1/rooms", Map.of("name", "又一桌", "mode", "HUMAN_VS_BOT", "tableCapacity", 2), "http://localhost:8080");
        assertEquals(409, duplicate.statusCode());
        assertEquals("ALREADY_IN_ROOM", mapper.readTree(duplicate.body()).path("code").asText());
        var denied = request(identity("旁观者"), "GET", "/api/demo/v1/rooms/" + room.path("roomId").asText(), null, null);
        assertEquals(403, denied.statusCode());
        assertTrue(mapper.readTree(denied.body()).path("data").isNull());
    }

    @Test void two_real_sessions_play_and_replayed_action_does_not_pay_twice() throws Exception {
        var a = identity("真人甲"); var b = identity("真人乙");
        var joined = data(a, "POST", "/rooms", Map.of("name", "联机测试", "mode", "HUMAN_VS_HUMAN", "tableCapacity", 2));
        var roomId = joined.path("roomId").asText();
        data(b, "POST", "/rooms/join", Map.of("roomCode", joined.path("roomCode").asText()));
        try (var wa = socket(a); var wb = socket(b)) {
            command(wa, a, roomId, "READY_MATCH", Map.of("ready", true));
            command(wb, b, roomId, "READY_MATCH", Map.of("ready", true));
            command(wa, a, roomId, "START_MATCH", Map.of());
            var before = data(a, "GET", "/rooms/" + roomId, null);
            assertEquals("IN_HAND", before.path("phase").asText());
            assertEquals(30, before.path("potTotal").asInt());
            assertEquals(2, before.path("seats").get(before.path("selfSeat").asInt()).path("holeCards").size());
            before.path("seats").forEach(seat -> {
                if (seat.path("seat").asInt() != before.path("selfSeat").asInt()) assertTrue(seat.path("holeCards").isNull());
            });
            var actor = before.path("actorSeat").asInt(); var actorClient = actor == 0 ? a : b; var actorSocket = actor == 0 ? wa : wb;
            var view = data(actorClient, "GET", "/rooms/" + roomId, null);
            var type = view.path("legalActions").path("types").toString().contains("CHECK") ? "CHECK" : "CALL";
            var id = UUID.randomUUID().toString();
            var message = Map.of("protocolVersion", "1.0", "type", "GAME_ACTION", "requestId", id,
                    "roomId", roomId, "expectedVersion", view.path("stateVersion").asLong(),
                    "handId", view.path("handId").asText(), "turnId", view.path("turnId").asText(), "payload", Map.of("actionType", type));
            actorSocket.send(message); var first = actorSocket.await("COMMAND_ACK", id);
            assertEquals("ACCEPTED", first.path("data").path("status").asText());
            var after = data(actorClient, "GET", "/rooms/" + roomId, null);
            actorSocket.send(message); var replay = actorSocket.await("COMMAND_ACK", id);
            var replayState = data(actorClient, "GET", "/rooms/" + roomId, null);
            assertEquals(first.path("data").path("acceptedVersion"), replay.path("data").path("acceptedVersion"));
            assertEquals(after.path("potTotal"), replayState.path("potTotal"));
            assertEquals(after.path("actions"), replayState.path("actions"));
            var stale = Map.of("protocolVersion", "1.0", "type", "READY_MATCH", "requestId", UUID.randomUUID().toString(), "roomId", roomId, "expectedVersion", 0, "payload", Map.of("ready", true));
            wa.send(stale);
            assertEquals("REJECTED", wa.await("COMMAND_ACK", (String) stale.get("requestId")).path("data").path("status").asText());
        }
    }

    void command(Socket socket, HttpClient client, String roomId, String type, Object payload) throws Exception {
        var view = data(client, "GET", "/rooms/" + roomId, null); var id = UUID.randomUUID().toString();
        socket.send(Map.of("protocolVersion", "1.0", "type", type, "requestId", id, "roomId", roomId,
                "expectedVersion", view.path("stateVersion").asLong(), "payload", payload));
        var ack = socket.await("COMMAND_ACK", id);
        assertEquals("ACCEPTED", ack.path("data").path("status").asText(), ack.toString());
    }

    Socket socket(HttpClient client) throws Exception {
        var listener = new Socket();
        listener.socket = client.newWebSocketBuilder().header("Origin", "http://localhost:8080")
                .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws/demo"), listener).get(5, TimeUnit.SECONDS);
        listener.await("CONNECTION_READY", null);
        return listener;
    }

    class Socket implements WebSocket.Listener, AutoCloseable {
        final BlockingQueue<JsonNode> messages = new LinkedBlockingQueue<>(); final StringBuilder pending = new StringBuilder(); WebSocket socket;
        @Override public void onOpen(WebSocket webSocket) { webSocket.request(1); }
        @Override public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            pending.append(data);
            if (last) {
                try { messages.add(mapper.readTree(pending.toString())); } catch (Exception error) { throw new AssertionError(error); }
                pending.setLength(0);
            }
            webSocket.request(1); return CompletableFuture.completedFuture(null);
        }
        void send(Object message) throws Exception { socket.sendText(mapper.writeValueAsString(message), true).get(5, TimeUnit.SECONDS); }
        JsonNode await(String type, String requestId) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (System.nanoTime() < deadline) {
                var next = messages.poll(100, TimeUnit.MILLISECONDS);
                if (next != null && type.equals(next.path("type").asText()) && (requestId == null || requestId.equals(next.path("requestId").asText()))) return next;
            }
            throw new AssertionError("Missing event: " + type + " " + requestId);
        }
        @Override public void close() { if (socket != null) socket.sendClose(WebSocket.NORMAL_CLOSURE, "test complete"); }
    }
}
