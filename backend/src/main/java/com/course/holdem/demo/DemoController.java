package com.course.holdem.demo;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import static com.course.holdem.demo.DemoJson.*;

@RestController
@Profile("demo")
@RequestMapping("/api/demo/v1")
class DemoController {
    private final DemoRoomService rooms;
    DemoController(DemoRoomService rooms) { this.rooms = rooms; }

    @GetMapping("/capabilities") Object capabilities() {
        return ok(map("scope", "LOCAL_DEMO", "supportedTableCapacities", List.of(2),
                "supportedModes", List.of("HUMAN_VS_HUMAN", "HUMAN_VS_BOT"), "persistence", false, "accounts", false, "protocolVersion", "1.0"));
    }

    @PostMapping("/session") Object createSession(@RequestBody JsonNode body, HttpServletRequest request) {
        fields(body, Set.of("nickname"), Set.of());
        String nickname = clean(text(body, "nickname"), 16);
        var session = request.getSession(true);
        DemoIdentity identity;
        synchronized (session) {
            identity = (DemoIdentity) session.getAttribute(DemoIdentity.SESSION_ATTRIBUTE);
            if (identity == null) {
                identity = rooms.newIdentity(nickname);
                session.setAttribute(DemoIdentity.SESSION_ATTRIBUTE, identity);
            } else if (!nickname.equals(identity.nickname)) {
                if (identity.currentRoomId != null) throw new DemoException(409, "ILLEGAL_ACTION", "请先离开当前房间再修改试玩昵称");
                identity.nickname = nickname;
            }
        }
        return ok(sessionData(identity));
    }
    @GetMapping("/session") Object getSession(HttpServletRequest request) { return ok(sessionData(identity(request))); }
    @PostMapping("/rooms") @ResponseStatus(HttpStatus.CREATED)
    Object createRoom(@RequestBody JsonNode body, HttpServletRequest request) {
        var identity = identity(request);
        fields(body, Set.of("name", "mode", "tableCapacity"), Set.of());
        if (integer(body, "tableCapacity") != 2) throw invalid("试玩仅开放2人桌");
        String mode = text(body, "mode");
        if (!Set.of("HUMAN_VS_BOT", "HUMAN_VS_HUMAN").contains(mode)) throw invalid("无效模式");
        return ok(rooms.create(identity, clean(text(body, "name"), 30), mode));
    }
    @PostMapping("/rooms/join") Object joinRoom(@RequestBody JsonNode body, HttpServletRequest request) {
        var identity = identity(request); fields(body, Set.of("roomCode"), Set.of());
        String code = text(body, "roomCode");
        if (!code.matches("[0-9]{6}")) throw invalid("房间号应为6位数字字符串");
        return ok(rooms.join(identity, code));
    }
    @GetMapping("/rooms/{roomId}") Object snapshot(@PathVariable String roomId, HttpServletRequest request) {
        if (!roomId.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) throw invalid("无效房间ID");
        return ok(rooms.snapshot(identity(request), roomId));
    }
    static DemoIdentity identity(HttpServletRequest request) {
        var session = request.getSession(false);
        var identity = session == null ? null : (DemoIdentity) session.getAttribute(DemoIdentity.SESSION_ATTRIBUTE);
        if (identity == null) throw new DemoException(401, "UNAUTHENTICATED", "请先填写试玩昵称");
        return identity;
    }
    private Object sessionData(DemoIdentity identity) { return map("userId", identity.userId, "nickname", identity.nickname, "currentRoomId", identity.currentRoomId); }
}
