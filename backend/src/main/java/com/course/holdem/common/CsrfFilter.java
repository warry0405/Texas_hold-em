package com.course.holdem.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Requires the session CSRF token on every mutating formal API call. */
@Component
@Profile("formal")
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
public class CsrfFilter extends OncePerRequestFilter {
    private final ObjectMapper mapper;

    public CsrfFilter(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean mutating = !List.of("GET", "HEAD", "OPTIONS").contains(request.getMethod());
        if (mutating && request.getRequestURI().startsWith("/api/v1/")) {
            HttpSession session = request.getSession(false);
            String expected = session == null ? null : (String) session.getAttribute(CsrfTokens.ATTRIBUTE);
            String provided = request.getHeader(CsrfTokens.HEADER);
            if (expected == null || provided == null || !MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8), provided.getBytes(StandardCharsets.UTF_8))) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType("application/json;charset=UTF-8");
                mapper.writeValue(response.getWriter(),
                        ApiResponse.error("CSRF_INVALID", "请求校验失败，请刷新页面后重试"));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
