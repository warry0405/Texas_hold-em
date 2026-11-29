package com.course.holdem.auth;

import static com.course.holdem.common.ApiResponse.ok;

import com.course.holdem.common.ApiResponse;
import com.course.holdem.common.CsrfTokens;
import com.course.holdem.profile.ProfileData;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** H01—H04: CSRF token, registration, login and logout. */
@RestController
@Profile("formal")
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @GetMapping("/csrf")
    public ApiResponse csrf(HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        return ok(Map.of("headerName", CsrfTokens.HEADER, "token", CsrfTokens.ensure(session)));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse register(@RequestBody RegisterRequest body) {
        long userId = auth.register(body);
        return ok(Map.of("userId", Long.toString(userId)));
    }

    @PostMapping("/login")
    public ApiResponse login(@RequestBody LoginRequest body, HttpServletRequest request) {
        UserRow row = auth.authenticate(body, request.getRemoteAddr());
        request.changeSessionId();
        HttpSession session = request.getSession(true);
        SessionUser.bind(session, row.getId());
        CsrfTokens.rotate(session);
        return ok(new ProfileData(Long.toString(row.getId()), row.getNickname(), row.getAvatarId()));
    }

    @PostMapping("/logout")
    public ApiResponse logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return ok(Map.of());
    }
}
