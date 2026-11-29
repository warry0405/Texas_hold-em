package com.course.holdem.history;

import static com.course.holdem.common.ApiResponse.ok;

import com.course.holdem.auth.SessionUser;
import com.course.holdem.common.ApiException;
import com.course.holdem.common.ApiResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** H18/H19/H20: the caller's own match and hand history. */
@RestController
@Profile("formal")
@RequestMapping("/api/v1/history")
public class HistoryController {
    private final HistoryService history;

    public HistoryController(HistoryService history) {
        this.history = history;
    }

    @GetMapping("/matches")
    public ApiResponse matches(@RequestParam(defaultValue = "1") int page,
                               @RequestParam(defaultValue = "20") int pageSize,
                               @RequestParam(required = false) String mode,
                               @RequestParam(required = false) Integer tableCapacity,
                               HttpSession session) {
        return ok(history.matches(SessionUser.require(session), page, pageSize, mode, tableCapacity));
    }

    @GetMapping("/matches/{matchId}")
    public ApiResponse match(@PathVariable String matchId, HttpSession session) {
        return ok(history.match(SessionUser.require(session), id(matchId)));
    }

    @GetMapping("/hands/{handId}")
    public ApiResponse hand(@PathVariable String handId, HttpSession session) {
        return ok(history.hand(SessionUser.require(session), id(handId)));
    }

    private long id(String value) {
        if (value == null || !value.matches("[1-9][0-9]{0,18}")) {
            throw new ApiException(400, "VALIDATION_ERROR", "编号格式不正确");
        }
        return Long.parseLong(value);
    }
}
