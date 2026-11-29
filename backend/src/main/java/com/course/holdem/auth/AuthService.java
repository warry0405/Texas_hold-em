package com.course.holdem.auth;

import com.course.holdem.common.ApiException;
import com.course.holdem.common.Checks;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registration and credential verification. */
@Service
@Profile("formal")
public class AuthService {
    private static final String DUMMY_HASH = "$2a$10$C6UzMDM.H6dfI/f/IKcEe.7ZLp1zS6fGC0WZ7pYk1cQb5Tf1r8z3a";

    private final UserMapper users;
    private final PasswordEncoder encoder;
    private final LoginRateLimiter limiter;

    public AuthService(UserMapper users, PasswordEncoder encoder, LoginRateLimiter limiter) {
        this.users = users;
        this.encoder = encoder;
        this.limiter = limiter;
    }

    @Transactional
    public long register(RegisterRequest request) {
        String username = Checks.username(request.username());
        String normalized = Checks.usernameNormalized(username);
        String password = Checks.password(request.password());
        String nickname = Checks.nickname(request.nickname());
        String avatar = Checks.avatar(request.avatarId());
        if (users.findByNormalized(normalized) != null) {
            throw new ApiException(409, "USERNAME_EXISTS", "用户名已被占用");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        UserRow row = new UserRow();
        row.setUsername(username);
        row.setUsernameNormalized(normalized);
        row.setPasswordHash(encoder.encode(password));
        row.setNickname(nickname);
        row.setAvatarId(avatar);
        row.setCreatedAt(now);
        row.setUpdatedAt(now);
        try {
            users.insert(row);
        } catch (DuplicateKeyException duplicate) {
            throw new ApiException(409, "USERNAME_EXISTS", "用户名已被占用");
        }
        return row.getId();
    }

    public UserRow authenticate(LoginRequest request, String clientIp) {
        String username = Checks.username(request.username());
        String normalized = Checks.usernameNormalized(username);
        String password = Checks.password(request.password());
        limiter.check(clientIp, normalized);
        UserRow row = users.findByNormalized(normalized);
        if (row == null) {
            encoder.matches(password, DUMMY_HASH);
            limiter.failed(clientIp, normalized);
            throw new ApiException(401, "INVALID_CREDENTIALS", "用户名或密码不正确");
        }
        if (!encoder.matches(password, row.getPasswordHash())) {
            limiter.failed(clientIp, normalized);
            throw new ApiException(401, "INVALID_CREDENTIALS", "用户名或密码不正确");
        }
        limiter.succeeded(clientIp, normalized);
        return row;
    }

    public UserRow require(long userId) {
        UserRow row = users.findById(userId);
        if (row == null) {
            throw new ApiException(401, "UNAUTHENTICATED", "请先登录");
        }
        return row;
    }
}
