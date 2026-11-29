package com.course.holdem.history;

import java.time.LocalDateTime;

/** Row of game_match plus the querying player's seat. */
public class MatchRow {
    private Long id;
    private String roomId;
    private String roomCode;
    private String mode;
    private String status;
    private String endReason;
    private int tableCapacity;
    private long initialTotal;
    private int smallBlind;
    private int bigBlind;
    private int initialStack;
    private String winnerSeatsJson;
    private String botProfile;
    private String deckSnapshotJson;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private Integer selfSeat;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRoomId() { return roomId; }
    public void setRoomId(String roomId) { this.roomId = roomId; }
    public String getRoomCode() { return roomCode; }
    public void setRoomCode(String roomCode) { this.roomCode = roomCode; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getEndReason() { return endReason; }
    public void setEndReason(String endReason) { this.endReason = endReason; }
    public int getTableCapacity() { return tableCapacity; }
    public void setTableCapacity(int tableCapacity) { this.tableCapacity = tableCapacity; }
    public long getInitialTotal() { return initialTotal; }
    public void setInitialTotal(long initialTotal) { this.initialTotal = initialTotal; }
    public int getSmallBlind() { return smallBlind; }
    public void setSmallBlind(int smallBlind) { this.smallBlind = smallBlind; }
    public int getBigBlind() { return bigBlind; }
    public void setBigBlind(int bigBlind) { this.bigBlind = bigBlind; }
    public int getInitialStack() { return initialStack; }
    public void setInitialStack(int initialStack) { this.initialStack = initialStack; }
    public String getWinnerSeatsJson() { return winnerSeatsJson; }
    public void setWinnerSeatsJson(String winnerSeatsJson) { this.winnerSeatsJson = winnerSeatsJson; }
    public String getBotProfile() { return botProfile; }
    public void setBotProfile(String botProfile) { this.botProfile = botProfile; }
    public String getDeckSnapshotJson() { return deckSnapshotJson; }
    public void setDeckSnapshotJson(String deckSnapshotJson) { this.deckSnapshotJson = deckSnapshotJson; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }
    public LocalDateTime getEndedAt() { return endedAt; }
    public void setEndedAt(LocalDateTime endedAt) { this.endedAt = endedAt; }
    public Integer getSelfSeat() { return selfSeat; }
    public void setSelfSeat(Integer selfSeat) { this.selfSeat = selfSeat; }
}
