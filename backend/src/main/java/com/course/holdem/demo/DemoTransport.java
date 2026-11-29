package com.course.holdem.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

/** Local demo transport only; room commands remain serialized by DemoRoomService. */
@Configuration(proxyBeanMethods = false)
@EnableWebSocket
@Profile("demo")
class DemoTransport implements WebSocketConfigurer {
    private static final int MAX_TEXT_BYTES = 16 * 1024;
    private final DemoRoomService rooms;
    private final ObjectMapper mapper;
    private final Set<String> allowedOrigins;

    DemoTransport(DemoRoomService rooms, ObjectMapper mapper,
                  @Value("${holdem.allowed-origins}") String allowedOrigins) {
        this.rooms = rooms;
        this.mapper = mapper;
        this.allowedOrigins = java.util.Arrays.stream(allowedOrigins.split(","))
                .map(String::strip).filter(value -> !value.isEmpty())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(new DemoSocketHandler(rooms), "/ws/demo")
                .addInterceptors(new DemoHandshake(allowedOrigins))
                .setAllowedOrigins(allowedOrigins.toArray(String[]::new));
    }

    @Bean
    ServletServerContainerFactoryBean demoWebSocketContainer() {
        var container = new ServletServerContainerFactoryBean();
        container.setMaxTextMessageBufferSize(MAX_TEXT_BYTES);
        container.setMaxBinaryMessageBufferSize(MAX_TEXT_BYTES);
        return container;
    }

    @Bean
    FilterRegistrationBean<OncePerRequestFilter> demoOriginGuard() {
        var filter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                            FilterChain chain) throws ServletException, IOException {
                if (!Set.of("GET", "HEAD", "OPTIONS").contains(request.getMethod())) {
                    var origins = request.getHeaders("Origin");
                    String origin = origins.hasMoreElements() ? origins.nextElement() : null;
                    if (origin == null || origins.hasMoreElements() || !allowedOrigins.contains(origin)) {
                        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                        response.setContentType("application/json");
                        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                        mapper.writeValue(response.getWriter(), DemoJson.error("FORBIDDEN", "试玩修改请求必须来自本地页面"));
                        return;
                    }
                }
                chain.doFilter(request, response);
            }
        };
        var registration = new FilterRegistrationBean<OncePerRequestFilter>(filter);
        registration.setName("demoOriginGuard");
        registration.addUrlPatterns("/api/demo/v1/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        return registration;
    }

    private static final class DemoHandshake implements HandshakeInterceptor {
        private final Set<String> allowedOrigins;

        DemoHandshake(Set<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }

        @Override
        public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                       WebSocketHandler handler, Map<String, Object> attributes) {
            if (!(request instanceof ServletServerHttpRequest servletRequest)) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            HttpSession session = servletRequest.getServletRequest().getSession(false);
            DemoIdentity identity = null;
            try {
                if (session != null && session.getAttribute(DemoIdentity.SESSION_ATTRIBUTE) instanceof DemoIdentity found) {
                    identity = found;
                }
            } catch (IllegalStateException expired) {
                // The servlet container may invalidate the session during handshake.
            }
            if (identity == null) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            var origins = request.getHeaders().get("Origin");
            if (origins == null || origins.size() != 1 || !allowedOrigins.contains(origins.get(0))) {
                response.setStatusCode(HttpStatus.FORBIDDEN);
                return false;
            }
            attributes.put("identity", identity);
            attributes.put("httpSession", session);
            return true;
        }

        @Override
        public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler handler, Exception exception) { }
    }

    private static final class DemoSocketHandler extends TextWebSocketHandler {
        private final DemoRoomService rooms;
        private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

        DemoSocketHandler(DemoRoomService rooms) {
            this.rooms = rooms;
        }

        @Override
        public void afterConnectionEstablished(WebSocketSession rawSession) throws Exception {
            rawSession.setTextMessageSizeLimit(MAX_TEXT_BYTES);
            var session = new ConcurrentWebSocketSessionDecorator(rawSession, 10_000, 64 * 1024);
            sessions.put(rawSession.getId(), session);
            var identity = (DemoIdentity) rawSession.getAttributes().get("identity");
            if (!identityStillValid(rawSession, identity)) {
                rooms.expired(identity, session);
                return;
            }
            rooms.connected(identity, session);
        }

        @Override
        protected void handleTextMessage(WebSocketSession rawSession, TextMessage message) throws Exception {
            var identity = (DemoIdentity) rawSession.getAttributes().get("identity");
            var session = sessions.get(rawSession.getId());
            if (session == null) {
                rawSession.close(CloseStatus.SERVER_ERROR);
                return;
            }
            if (!identityStillValid(rawSession, identity)) {
                rooms.expired(identity, session);
                return;
            }
            if (message.getPayload().getBytes(StandardCharsets.UTF_8).length > MAX_TEXT_BYTES) {
                session.close(CloseStatus.TOO_BIG_TO_PROCESS);
                return;
            }
            rooms.receive(identity, session, message.getPayload());
        }

        @Override
        public void afterConnectionClosed(WebSocketSession rawSession, CloseStatus status) {
            var session = sessions.remove(rawSession.getId());
            var identity = (DemoIdentity) rawSession.getAttributes().get("identity");
            if (session != null && identity != null) rooms.disconnected(identity, session);
        }

        @Override
        public void handleTransportError(WebSocketSession rawSession, Throwable exception) throws Exception {
            if (rawSession.isOpen()) rawSession.close(CloseStatus.SERVER_ERROR);
        }

        private boolean identityStillValid(WebSocketSession session, DemoIdentity identity) {
            Object attribute = session.getAttributes().get("httpSession");
            if (identity == null || !(attribute instanceof HttpSession httpSession)) return false;
            try {
                return httpSession.getAttribute(DemoIdentity.SESSION_ATTRIBUTE) == identity;
            } catch (IllegalStateException expired) {
                return false;
            }
        }
    }
}
