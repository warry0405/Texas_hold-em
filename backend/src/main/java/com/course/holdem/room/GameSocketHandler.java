package com.course.holdem.room;

import com.course.holdem.auth.SessionUser;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** /ws/game: authenticated socket, size-limited text commands, one connection per account. */
@Component
@Profile("formal")
public class GameSocketHandler extends TextWebSocketHandler {
    private static final int MAX_TEXT_BYTES = 16 * 1024;

    private final RoomService rooms;
    private final ConnectionRegistry connections;
    private final Map<String, WebSocketSession> decorated = new ConcurrentHashMap<>();

    public GameSocketHandler(RoomService rooms, ConnectionRegistry connections) {
        this.rooms = rooms;
        this.connections = connections;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession raw) throws Exception {
        raw.setTextMessageSizeLimit(MAX_TEXT_BYTES);
        Long userId = (Long) raw.getAttributes().get(SessionUser.ATTRIBUTE);
        if (userId == null) {
            raw.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        WebSocketSession session = new ConcurrentWebSocketSessionDecorator(raw, 10_000, 64 * 1024);
        decorated.put(raw.getId(), session);
        connections.put(userId, session);
        var ready = new java.util.LinkedHashMap<String, Object>();
        ready.put("userId", Long.toString(userId));
        ready.put("currentRoomId", rooms.currentRoomId(userId));
        connections.send(session, Wire.map(
                "protocolVersion", "1.0",
                "type", "CONNECTION_READY",
                "requestId", null,
                "roomId", null,
                "stateVersion", null,
                "serverTime", RoomView.time(java.time.Instant.now()),
                "data", ready));
        rooms.connected(userId);
    }

    @Override
    protected void handleTextMessage(WebSocketSession raw, TextMessage message) {
        Long userId = (Long) raw.getAttributes().get(SessionUser.ATTRIBUTE);
        WebSocketSession session = decorated.get(raw.getId());
        if (userId == null || session == null) {
            closeQuietly(raw);
            return;
        }
        if (message.getPayload().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_TEXT_BYTES) {
            connections.close(session, CloseStatus.TOO_BIG_TO_PROCESS.getCode(), "message too large");
            return;
        }
        if (!connections.get(userId).getId().equals(session.getId())) {
            return;
        }
        rooms.receive(userId, message.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession raw, CloseStatus status) {
        WebSocketSession session = decorated.remove(raw.getId());
        Long userId = (Long) raw.getAttributes().get(SessionUser.ATTRIBUTE);
        if (userId != null && session != null) {
            connections.remove(userId, session);
            rooms.disconnected(userId);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession raw, Throwable exception) throws Exception {
        if (raw.isOpen()) {
            raw.close(CloseStatus.SERVER_ERROR);
        }
    }

    private void closeQuietly(WebSocketSession session) {
        try {
            session.close(CloseStatus.POLICY_VIOLATION);
        } catch (Exception ignored) {
            // Already closed.
        }
    }
}
