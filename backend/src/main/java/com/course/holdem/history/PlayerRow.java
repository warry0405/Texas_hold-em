package com.course.holdem.history;

import java.time.LocalDateTime;

/** Row of match_player. */
public class PlayerRow {
    private Long id;
    private Long matchId;
    private int seat;
    private String participantType;
    private Long userId;
    private String displayNameSnapshot;
    private String avatarSnapshot;
    private long currentStack;
    private long cashOutStack;
    private Integer finishRank;
    private LocalDateTime eliminatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getMatchId() { return matchId; }
    public void setMatchId(Long matchId) { this.matchId = matchId; }
    public int getSeat() { return seat; }
    public void setSeat(int seat) { this.seat = seat; }
    public String getParticipantType() { return participantType; }
    public void setParticipantType(String participantType) { this.participantType = participantType; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getDisplayNameSnapshot() { return displayNameSnapshot; }
    public void setDisplayNameSnapshot(String displayNameSnapshot) { this.displayNameSnapshot = displayNameSnapshot; }
    public String getAvatarSnapshot() { return avatarSnapshot; }
    public void setAvatarSnapshot(String avatarSnapshot) { this.avatarSnapshot = avatarSnapshot; }
    public long getCurrentStack() { return currentStack; }
    public void setCurrentStack(long currentStack) { this.currentStack = currentStack; }
    public long getCashOutStack() { return cashOutStack; }
    public void setCashOutStack(long cashOutStack) { this.cashOutStack = cashOutStack; }
    public Integer getFinishRank() { return finishRank; }
    public void setFinishRank(Integer finishRank) { this.finishRank = finishRank; }
    public LocalDateTime getEliminatedAt() { return eliminatedAt; }
    public void setEliminatedAt(LocalDateTime eliminatedAt) { this.eliminatedAt = eliminatedAt; }
}
