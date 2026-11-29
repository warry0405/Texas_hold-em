package com.course.holdem.room;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/** One live game socket per account; a new connection replaces the old one (code 4001). */
@Component
@Profile("formal")
public class ConnectionRegistry {
    private final Map<Long, WebSocketSession> connections = new ConcurrentHashMap<>();
    private final ObjectMapper mapper;

    public ConnectionRegistry(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public void put(long userId, WebSocketSession session) {
        WebSocketSession previous = connections.put(userId, session);
        if (previous != null && !previous.getId().equals(session.getId())) {
            close(previous, 4001, "连接已在另一页面打开");
        }
    }

    public void remove(long userId, WebSocketSession session) {
        connections.remove(userId, session);
    }

    public boolean connected(long userId) {
        WebSocketSession session = connections.get(userId);
        return session != null && session.isOpen();
    }

    public WebSocketSession get(long userId) {
        return connections.get(userId);
    }

    public void send(long userId, Object payload) {
        send(connections.get(userId), payload);
    }

    public void send(WebSocketSession session, Object payload) {
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            session.sendMessage(new TextMessage(mapper.writeValueAsString(payload)));
        } catch (Exception failure) {
            close(session, 1011, "transport error");
        }
    }

    public void close(WebSocketSession session, int code, String reason) {
        try {
            session.close(new CloseStatus(code, reason));
        } catch (Exception ignored) {
            // The socket may already be closed by the peer.
        }
    }
}
