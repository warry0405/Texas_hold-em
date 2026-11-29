package com.course.holdem.profile;

import com.course.holdem.auth.UserMapper;
import com.course.holdem.auth.UserRow;
import com.course.holdem.common.ApiException;
import com.course.holdem.common.Checks;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Profile reads/updates and per-mode records aggregated from finished matches. */
@Service
@Profile("formal")
public class ProfileService {
    private static final List<String> MODES = List.of("HUMAN_VS_HUMAN", "HUMAN_VS_BOT");

    private final UserMapper users;
    private final StatsMapper stats;
    private final com.course.holdem.room.RoomService rooms;

    public ProfileService(UserMapper users, StatsMapper stats, com.course.holdem.room.RoomService rooms) {
        this.users = users;
        this.stats = stats;
        this.rooms = rooms;
    }

    public MeData me(long userId) {
        UserRow row = require(userId);
        Map<String, StatsRow> byMode = stats.aggregate(userId).stream()
                .collect(Collectors.toMap(StatsRow::getMode, Function.identity(), (left, right) -> left));
        List<ModeStats> list = new ArrayList<>();
        for (String mode : MODES) {
            StatsRow value = byMode.get(mode);
            long played = value == null ? 0 : value.getPlayed();
            long wins = value == null ? 0 : value.getWins();
            long losses = value == null ? 0 : value.getLosses();
            list.add(new ModeStats(mode, played, wins, losses, wins * 3));
        }
        return new MeData(Long.toString(row.getId()), row.getNickname(), row.getAvatarId(),
                row.getUsername(), List.copyOf(list), rooms.currentRoomId(userId));
    }

    @Transactional
    public ProfileData update(long userId, ProfileUpdateRequest request) {
        UserRow row = require(userId);
        String nickname = Checks.nickname(request.nickname());
        String avatar = Checks.avatar(request.avatarId());
        row.setNickname(nickname);
        row.setAvatarId(avatar);
        row.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        users.updateProfile(row);
        return new ProfileData(Long.toString(row.getId()), nickname, avatar);
    }

    private UserRow require(long userId) {
        UserRow row = users.findById(userId);
        if (row == null) {
            throw new ApiException(401, "UNAUTHENTICATED", "请先登录");
        }
        return row;
    }
}
