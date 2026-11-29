package com.course.holdem.deck;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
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
class DeckHttpTest {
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
        jdbc.update("DELETE FROM deck_template WHERE owner_user_id IS NOT NULL");
    }

    @Test
    void system_template_is_read_only_and_owned_templates_roundtrip() throws Exception {
        Client client = new Client();
        client.signup("deck_user", "牌组甲");

        JsonNode page = client.get("/api/v1/deck-templates").path("data");
        assertEquals(1, page.path("total").asInt());
        JsonNode system = page.path("items").get(0);
        assertEquals("101", system.path("deckTemplateId").asText());
        assertTrue(system.path("isSystem").asBoolean());
        assertEquals(52, system.path("cardCount").asInt());

        JsonNode detail = client.get("/api/v1/deck-templates/101").path("data");
        assertEquals(52, detail.path("cardOrder").size());

        JsonNode patchSystem = client.patch("/api/v1/deck-templates/101", Map.of(
                "name", "改系统", "description", "", "cardOrder", fullDeck(), "expectedVersion", 1));
        assertEquals("FORBIDDEN", patchSystem.path("code").asText());

        JsonNode created = client.post("/api/v1/deck-templates", Map.of(
                "name", "我的牌组", "description", "练习用", "cardOrder", reversedDeck()));
        assertEquals("OK", created.path("code").asText());
        String deckId = created.path("data").path("deckTemplateId").asText();
        assertEquals(1, created.path("data").path("version").asInt());
        assertEquals(2, client.get("/api/v1/deck-templates").path("data").path("total").asInt());

        JsonNode updated = client.patch("/api/v1/deck-templates/" + deckId, Map.of(
                "name", "我的牌组改", "description", "改过", "cardOrder", fullDeck(), "expectedVersion", 1));
        assertEquals(2, updated.path("data").path("version").asInt());

        JsonNode stale = client.patch("/api/v1/deck-templates/" + deckId, Map.of(
                "name", "旧版本", "description", "", "cardOrder", fullDeck(), "expectedVersion", 1));
        assertEquals("VERSION_CONFLICT", stale.path("code").asText());

        JsonNode loaded = client.get("/api/v1/deck-templates/" + deckId).path("data");
        assertEquals("我的牌组改", loaded.path("name").asText());
        assertEquals(52, loaded.path("cardOrder").size());

        JsonNode deleted = client.delete("/api/v1/deck-templates/" + deckId);
        assertEquals("OK", deleted.path("code").asText());
        assertEquals(1, client.get("/api/v1/deck-templates").path("data").path("total").asInt());
        assertEquals("RESOURCE_NOT_FOUND", client.get("/api/v1/deck-templates/" + deckId).path("code").asText());
    }

    @Test
    void invalid_decks_are_rejected() throws Exception {
        Client client = new Client();
        client.signup("deck_user2", "牌组乙");

        assertEquals("DECK_INVALID", client.post("/api/v1/deck-templates", Map.of(
                "name", "少一张", "description", "", "cardOrder", fullDeck().subList(0, 51)))
                .path("code").asText());
        List<String> duplicate = new ArrayList<>(fullDeck());
        duplicate.set(1, duplicate.get(0));
        assertEquals("DECK_INVALID", client.post("/api/v1/deck-templates", Map.of(
                "name", "重复", "description", "", "cardOrder", duplicate)).path("code").asText());
        List<String> bad = new ArrayList<>(fullDeck());
        bad.set(0, "1z");
        assertEquals("DECK_INVALID", client.post("/api/v1/deck-templates", Map.of(
                "name", "非法牌", "description", "", "cardOrder", bad)).path("code").asText());

        Client anonymous = new Client();
        assertEquals("UNAUTHENTICATED", anonymous.get("/api/v1/deck-templates").path("code").asText());
    }

    private List<String> fullDeck() {
        List<String> cards = new ArrayList<>();
        for (char rank : "23456789TJQKA".toCharArray()) {
            for (char suit : "cdhs".toCharArray()) {
                cards.add("" + rank + suit);
            }
        }
        return cards;
    }

    private List<String> reversedDeck() {
        List<String> cards = fullDeck();
        java.util.Collections.reverse(cards);
        return cards;
    }

    private final class Client {
        final CookieManager cookies = new CookieManager();
        final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();
        String csrf;

        void signup(String username, String nickname) throws Exception {
            csrf = get("/api/v1/auth/csrf").path("data").path("token").asText();
            JsonNode registered = post("/api/v1/auth/register", Map.of("username", username,
                    "password", "DemoPass17", "nickname", nickname, "avatarId", "avatar-01"));
            assertEquals("OK", registered.path("code").asText());
            csrf = get("/api/v1/auth/csrf").path("data").path("token").asText();
            JsonNode login = post("/api/v1/auth/login", Map.of("username", username, "password", "DemoPass17"));
            assertEquals("OK", login.path("code").asText());
            csrf = get("/api/v1/auth/csrf").path("data").path("token").asText();
        }

        JsonNode get(String path) throws Exception {
            HttpRequest request = HttpRequest.newBuilder(URI.create(base() + path)).GET().build();
            return mapper.readTree(http.send(request, HttpResponse.BodyHandlers.ofString(
                    StandardCharsets.UTF_8)).body());
        }

        JsonNode post(String path, Object body) throws Exception {
            return send("POST", path, body);
        }

        JsonNode patch(String path, Object body) throws Exception {
            return send("PATCH", path, body);
        }

        JsonNode delete(String path) throws Exception {
            HttpRequest request = HttpRequest.newBuilder(URI.create(base() + path))
                    .header("X-CSRF-TOKEN", csrf)
                    .DELETE()
                    .build();
            return mapper.readTree(http.send(request, HttpResponse.BodyHandlers.ofString(
                    StandardCharsets.UTF_8)).body());
        }

        private JsonNode send(String method, String path, Object body) throws Exception {
            HttpRequest request = HttpRequest.newBuilder(URI.create(base() + path))
                    .header("Content-Type", "application/json")
                    .header("X-CSRF-TOKEN", csrf)
                    .method(method, HttpRequest.BodyPublishers.ofString(
                            mapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();
            return mapper.readTree(http.send(request, HttpResponse.BodyHandlers.ofString(
                    StandardCharsets.UTF_8)).body());
        }

        String base() {
            return "http://127.0.0.1:" + port;
        }
    }
}
