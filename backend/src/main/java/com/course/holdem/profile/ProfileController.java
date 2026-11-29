package com.course.holdem.profile;

import static com.course.holdem.common.ApiResponse.ok;

import com.course.holdem.auth.SessionUser;
import com.course.holdem.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** H05/H06: current account and profile update. */
@RestController
@Profile("formal")
@RequestMapping("/api/v1")
public class ProfileController {
    private final ProfileService profiles;

    public ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping("/me")
    public ApiResponse me(HttpServletRequest request) {
        return ok(profiles.me(SessionUser.require(request.getSession(false))));
    }

    @PatchMapping("/me")
    public ApiResponse update(@RequestBody ProfileUpdateRequest body, HttpServletRequest request) {
        return ok(profiles.update(SessionUser.require(request.getSession(false)), body));
    }
}
