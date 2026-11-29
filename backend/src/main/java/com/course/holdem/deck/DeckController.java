package com.course.holdem.deck;

import static com.course.holdem.common.ApiResponse.ok;

import com.course.holdem.auth.SessionUser;
import com.course.holdem.common.ApiException;
import com.course.holdem.common.ApiResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** H13—H17: deck template listing, creation, reading, updating and soft deletion. */
@RestController
@Profile("formal")
@RequestMapping("/api/v1/deck-templates")
public class DeckController {
    private final DeckService decks;

    public DeckController(DeckService decks) {
        this.decks = decks;
    }

    @GetMapping
    public ApiResponse list(@RequestParam(defaultValue = "1") int page,
                            @RequestParam(defaultValue = "20") int pageSize,
                            HttpSession session) {
        return ok(decks.list(SessionUser.require(session), page, pageSize));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse create(@RequestBody DeckCreateRequest body, HttpSession session) {
        return ok(decks.create(SessionUser.require(session), body));
    }

    @GetMapping("/{id}")
    public ApiResponse get(@PathVariable String id, HttpSession session) {
        return ok(decks.get(SessionUser.require(session), deckId(id)));
    }

    @PatchMapping("/{id}")
    public ApiResponse update(@PathVariable String id, @RequestBody DeckUpdateRequest body, HttpSession session) {
        return ok(decks.update(SessionUser.require(session), deckId(id), body));
    }

    @DeleteMapping("/{id}")
    public ApiResponse delete(@PathVariable String id, HttpSession session) {
        return ok(decks.delete(SessionUser.require(session), deckId(id)));
    }

    private long deckId(String value) {
        if (value == null || !value.matches("[1-9][0-9]{0,18}")) {
            throw new ApiException(400, "VALIDATION_ERROR", "模板编号格式不正确");
        }
        return Long.parseLong(value);
    }
}
