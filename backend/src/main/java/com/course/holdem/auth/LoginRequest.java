package com.course.holdem.auth;

/** Body of POST /api/v1/auth/login. */
public record LoginRequest(String username, String password) { }
