package com.course.holdem.profile;

/** Public profile projection: userId is a decimal string per contract. */
public record ProfileData(String userId, String nickname, String avatarId) { }
