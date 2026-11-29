package com.course.holdem.room;

/** Body of POST /api/v1/matchmaking. */
public record MatchmakingRequest(int tableCapacity) { }
