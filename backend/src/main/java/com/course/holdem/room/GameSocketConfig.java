package com.course.holdem.room;

import com.course.holdem.auth.SessionUser;
import jakarta.servlet.http.HttpSession;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

/** Formal WebSocket endpoint: session-bound identity plus exact Origin allowlist. */
@Configuration(proxyBeanMethods = false)
@Profile("formal")
@EnableWebSocket
public class GameSocketConfig implements WebSocketConfigurer {
    private static final int MAX_TEXT_BYTES = 16 * 1024;

    private final GameSocketHandler handler;
    private final Set<String> allowedOrigins;

    public GameSocketConfig(GameSocketHandler handler,
                            @Value("${holdem.allowed-origins}") String allowedOrigins) {
        this.handler = handler;
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(","))
                .map(String::strip).filter(value -> !value.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/game")
                .addInterceptors(new GameHandshake(allowedOrigins))
                .setAllowedOrigins(allowedOrigins.toArray(String[]::new));
    }

    @Bean
    ServletServerContainerFactoryBean gameWebSocketContainer() {
        var container = new ServletServerContainerFactoryBean();
        container.setMaxTextMessageBufferSize(MAX_TEXT_BYTES);
        container.setMaxBinaryMessageBufferSize(MAX_TEXT_BYTES);
        return container;
    }

    private static final class GameHandshake implements HandshakeInterceptor {
        private final Set<String> allowedOrigins;

        GameHandshake(Set<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }

        @Override
        public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                       WebSocketHandler webSocketHandler, Map<String, Object> attributes) {
            if (!(request instanceof ServletServerHttpRequest servletRequest)) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            HttpSession session = servletRequest.getServletRequest().getSession(false);
            Long userId = SessionUser.id(session);
            if (userId == null) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            var origins = request.getHeaders().get("Origin");
            if (origins == null || origins.size() != 1 || !allowedOrigins.contains(origins.get(0))) {
                response.setStatusCode(HttpStatus.FORBIDDEN);
                return false;
            }
            attributes.put(SessionUser.ATTRIBUTE, userId);
            attributes.put("httpSession", session);
            return true;
        }

        @Override
        public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler webSocketHandler, Exception exception) { }
    }
}
