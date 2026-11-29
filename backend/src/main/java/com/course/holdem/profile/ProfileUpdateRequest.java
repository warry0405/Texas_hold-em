package com.course.holdem.profile;

/** Body of PATCH /api/v1/me; both fields are required by the contract. */
public record ProfileUpdateRequest(String nickname, String avatarId) { }
