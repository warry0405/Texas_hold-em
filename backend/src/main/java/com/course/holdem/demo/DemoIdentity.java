package com.course.holdem.demo;

final class DemoIdentity {
    static final String SESSION_ATTRIBUTE = "holdem.demo.identity";
    final String userId;
    volatile String nickname;
    volatile String currentRoomId;
    DemoIdentity(String userId, String nickname) { this.userId = userId; this.nickname = nickname; }
}
