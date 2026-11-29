package com.course.holdem.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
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
class AuthHttpTest {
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

    private final CookieManager cookies = new CookieManager();
    private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

    @BeforeEach
    void cleanUsers() {
        jdbc.update("DELETE FROM app_user");
    }

    @Test
    void register_login_profile_update_and_logout_roundtrip() throws Exception {
        String csrf = csrfToken();
        HttpResponse<String> registered = call("POST", "/api/v1/auth/register",
                Map.of("username", "student_a", "password", "DemoPass17",
                        "nickname", "玩家甲", "avatarId", "avatar-01"), csrf);
        assertEquals(201, registered.statusCode());
        JsonNode registerBody = mapper.readTree(registered.body());
        assertEquals("OK", registerBody.path("code").asText());
        assertTrue(registerBody.path("data").path("userId").asText().matches("[1-9][0-9]*"));
        assertTrue(registerBody.path("traceId").asText().length() > 0);

        HttpResponse<String> duplicate = call("POST", "/api/v1/auth/register",
                Map.of("username", "STUDENT_A", "password", "DemoPass17",
                        "nickname", "重复", "avatarId", "avatar-02"), csrf);
        assertEquals(409, duplicate.statusCode());
        assertEquals("USERNAME_EXISTS", mapper.readTree(duplicate.body()).path("code").asText());

        HttpResponse<String> noToken = call("POST", "/api/v1/auth/login",
                Map.of("username", "student_a", "password", "DemoPass17"), null);
        assertEquals(403, noToken.statusCode());
        assertEquals("CSRF_INVALID", mapper.readTree(noToken.body()).path("code").asText());

        HttpResponse<String> wrongPassword = call("POST", "/api/v1/auth/login",
                Map.of("username", "student_a", "password", "WrongPass17"), csrf);
        assertEquals(401, wrongPassword.statusCode());
        assertEquals("INVALID_CREDENTIALS", mapper.readTree(wrongPassword.body()).path("code").asText());

        HttpResponse<String> login = call("POST", "/api/v1/auth/login",
                Map.of("username", "student_a", "password", "DemoPass17"), csrf);
        assertEquals(200, login.statusCode());
        JsonNode loginBody = mapper.readTree(login.body());
        assertEquals("玩家甲", loginBody.path("data").path("nickname").asText());
        assertEquals("avatar-01", loginBody.path("data").path("avatarId").asText());

        String rotated = csrfToken();
        HttpResponse<String> me = call("GET", "/api/v1/me", null, null);
        assertEquals(200, me.statusCode());
        JsonNode meBody = mapper.readTree(me.body()).path("data");
        assertEquals("student_a", meBody.path("username").asText());
        assertEquals(2, meBody.path("statsByMode").size());
        assertEquals(0, meBody.path("statsByMode").get(0).path("points").asLong());
        assertTrue(meBody.path("currentRoomId").isNull());

        HttpResponse<String> patch = call("PATCH", "/api/v1/me",
                Map.of("nickname", "玩家甲改", "avatarId", "avatar-05"), rotated);
        assertEquals(200, patch.statusCode());
        assertEquals("玩家甲改", mapper.readTree(patch.body()).path("data").path("nickname").asText());

        HttpResponse<String> logout = call("POST", "/api/v1/auth/logout", Map.of(), rotated);
        assertEquals(200, logout.statusCode());
        assertEquals("OK", mapper.readTree(logout.body()).path("code").asText());

        HttpResponse<String> afterLogout = call("GET", "/api/v1/me", null, null);
        assertEquals(401, afterLogout.statusCode());
        assertEquals("UNAUTHENTICATED", mapper.readTree(afterLogout.body()).path("code").asText());
    }

    @Test
    void malformed_input_returns_validation_error_and_password_is_not_echoed() throws Exception {
        String csrf = csrfToken();
        HttpResponse<String> shortPassword = call("POST", "/api/v1/auth/register",
                Map.of("username", "student_b", "password", "short",
                        "nickname", "玩家乙", "avatarId", "avatar-01"), csrf);
        assertEquals(400, shortPassword.statusCode());
        assertEquals("VALIDATION_ERROR", mapper.readTree(shortPassword.body()).path("code").asText());

        HttpResponse<String> extraField = call("POST", "/api/v1/auth/register",
                Map.of("username", "student_b", "password", "DemoPass17",
                        "nickname", "玩家乙", "avatarId", "avatar-01", "role", "ADMIN"), csrf);
        assertEquals(400, extraField.statusCode());

        HttpResponse<String> valid = call("POST", "/api/v1/auth/register",
                Map.of("username", "student_c", "password", "DemoPass17",
                        "nickname", "玩家丙", "avatarId", "avatar-01"), csrf);
        assertEquals(201, valid.statusCode());
        String hash = jdbc.queryForObject(
                "SELECT password_hash FROM app_user WHERE username_normalized='student_c'", String.class);
        assertNotNull(hash);
        assertTrue(hash.startsWith("$2"));
        assertTrue(!hash.contains("DemoPass17"));
    }

    private String csrfToken() throws Exception {
        HttpResponse<String> response = call("GET", "/api/v1/auth/csrf", null, null);
        assertEquals(200, response.statusCode());
        return mapper.readTree(response.body()).path("data").path("token").asText();
    }

    private HttpResponse<String> call(String method, String path, Object body, String csrf) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json");
        if (csrf != null) {
            builder.header("X-CSRF-TOKEN", csrf);
        }
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.method(method, HttpRequest.BodyPublishers.ofString(
                    mapper.writeValueAsString(body), StandardCharsets.UTF_8));
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}
