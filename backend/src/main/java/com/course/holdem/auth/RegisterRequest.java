package com.course.holdem.auth;

/** Body of POST /api/v1/auth/register. */
public record RegisterRequest(String username, String password, String nickname, String avatarId) { }
