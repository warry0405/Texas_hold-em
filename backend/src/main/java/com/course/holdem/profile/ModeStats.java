package com.course.holdem.profile;

/** Win/loss/points record for one game mode. */
public record ModeStats(String mode, long played, long wins, long losses, long points) { }
