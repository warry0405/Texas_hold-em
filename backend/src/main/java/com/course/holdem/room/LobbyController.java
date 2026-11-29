package com.course.holdem.room;

import static com.course.holdem.common.ApiResponse.ok;

import com.course.holdem.auth.SessionUser;
import com.course.holdem.auth.UserMapper;
import com.course.holdem.auth.UserRow;
import com.course.holdem.common.ApiException;
import com.course.holdem.common.ApiResponse;
import jakarta.servlet.http.HttpSession;
import java.util.Set;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** H07/H08/H09: lobby list, room creation and joining by code. */
@RestController
@Profile("formal")
@RequestMapping("/api/v1")
public class LobbyController {
    private static final Set<String> MODES = Set.of("HUMAN_VS_HUMAN", "HUMAN_VS_BOT");
    private static final Set<String> VISIBILITIES = Set.of("PUBLIC", "PRIVATE");

    private final RoomService rooms;
    private final UserMapper users;
    private final com.course.holdem.deck.DeckService decks;

    public LobbyController(RoomService rooms, UserMapper users,
                           com.course.holdem.deck.DeckService decks) {
        this.rooms = rooms;
        this.users = users;
        this.decks = decks;
    }

    @GetMapping("/rooms")
    public ApiResponse list(@RequestParam(defaultValue = "1") int page,
                            @RequestParam(defaultValue = "20") int pageSize,
                            @RequestParam(required = false) Integer tableCapacity) {
        return ok(rooms.list(page, pageSize, tableCapacity));
    }

    @PostMapping("/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse create(@RequestBody CreateRoomRequest body, HttpSession session) {
        UserRow user = currentUser(session);
        String name = roomName(body.name());
        String mode = mode(body.mode());
        String visibility = visibility(body.visibility());
        if (body.tableCapacity() != 2) {
            throw new ApiException(409, "CAPACITY_NOT_ENABLED", "当前只开放2人桌");
        }
        if (body.deckTemplateId() == null || !body.deckTemplateId().matches("[1-9][0-9]{0,18}")) {
            throw new ApiException(400, "VALIDATION_ERROR", "牌组模板编号无效");
        }
        var deck = decks.requireVisible(user.getId(), Long.parseLong(body.deckTemplateId()));
        return ok(rooms.create(user.getId(), user.getNickname(), user.getAvatarId(), name, mode,
                visibility, deck.getCardOrderJson()));
    }

    @PostMapping("/rooms/join")
    public ApiResponse join(@RequestBody JoinRoomRequest body, HttpSession session) {
        UserRow user = currentUser(session);
        String code = body.roomCode();
        if (code == null || !code.matches("[0-9]{6}")) {
            throw new ApiException(400, "VALIDATION_ERROR", "房间号应为6位数字");
        }
        return ok(rooms.join(user.getId(), user.getNickname(), user.getAvatarId(), code));
    }

    @PostMapping("/matchmaking")
    public ApiResponse startMatchmaking(@RequestBody MatchmakingRequest body, HttpSession session) {
        UserRow user = currentUser(session);
        if (body.tableCapacity() != 2) {
            throw new ApiException(409, "CAPACITY_NOT_ENABLED", "当前只开放2人桌");
        }
        return ok(rooms.matchmaking(user.getId(), user.getNickname(), user.getAvatarId(), "HUMAN_VS_HUMAN"));
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/matchmaking")
    public ApiResponse cancelMatchmaking(HttpSession session) {
        return ok(rooms.cancelMatchmaking(SessionUser.require(session)));
    }

    private UserRow currentUser(HttpSession session) {
        UserRow user = users.findById(SessionUser.require(session));
        if (user == null) {
            throw new ApiException(401, "UNAUTHENTICATED", "请先登录");
        }
        return user;
    }

    private String roomName(String raw) {
        if (raw == null) {
            throw new ApiException(400, "VALIDATION_ERROR", "房间名不能为空");
        }
        String value = raw.strip();
        int length = value.codePointCount(0, value.length());
        if (length < 1 || length > 30 || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new ApiException(400, "VALIDATION_ERROR", "房间名需为1—30个非控制字符");
        }
        return value;
    }

    private String mode(String raw) {
        if (raw == null || !MODES.contains(raw)) {
            throw new ApiException(400, "VALIDATION_ERROR", "对战模式无效");
        }
        return raw;
    }

    private String visibility(String raw) {
        if (raw == null || !VISIBILITIES.contains(raw)) {
            throw new ApiException(400, "VALIDATION_ERROR", "可见性无效");
        }
        return raw;
    }
}
