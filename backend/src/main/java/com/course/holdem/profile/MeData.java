package com.course.holdem.profile;

import java.util.List;

/** H05 payload: identity, both mode stats and the current room if any. */
public record MeData(String userId, String nickname, String avatarId, String username,
                     List<ModeStats> statsByMode, String currentRoomId) { }
