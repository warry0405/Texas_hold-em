package com.course.holdem.room;

import static com.course.holdem.common.ApiResponse.ok;

import com.course.holdem.auth.SessionUser;
import com.course.holdem.common.ApiResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** H10: authenticated, privacy-filtered room snapshot. */
@RestController
@Profile("formal")
@RequestMapping("/api/v1")
public class RoomController {
    private final RoomService rooms;

    public RoomController(RoomService rooms) {
        this.rooms = rooms;
    }

    @GetMapping("/rooms/{roomId}")
    public ApiResponse snapshot(@PathVariable String roomId, HttpSession session) {
        if (!roomId.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
            throw new com.course.holdem.common.ApiException(400, "VALIDATION_ERROR", "房间编号无效");
        }
        return ok(rooms.snapshot(SessionUser.require(session), roomId));
    }
}
