package com.course.holdem.history;

import java.time.LocalDateTime;

/** Row of game_hand. */
public class HandRow {
    private Long id;
    private Long matchId;
    private int handNo;
    private int buttonSeat;
    private String status;
    private String endReason;
    private String startStacksJson;
    private String boardJson;
    private String revealedHolesJson;
    private String resultJson;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getMatchId() { return matchId; }
    public void setMatchId(Long matchId) { this.matchId = matchId; }
    public int getHandNo() { return handNo; }
    public void setHandNo(int handNo) { this.handNo = handNo; }
    public int getButtonSeat() { return buttonSeat; }
    public void setButtonSeat(int buttonSeat) { this.buttonSeat = buttonSeat; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getEndReason() { return endReason; }
    public void setEndReason(String endReason) { this.endReason = endReason; }
    public String getStartStacksJson() { return startStacksJson; }
    public void setStartStacksJson(String startStacksJson) { this.startStacksJson = startStacksJson; }
    public String getBoardJson() { return boardJson; }
    public void setBoardJson(String boardJson) { this.boardJson = boardJson; }
    public String getRevealedHolesJson() { return revealedHolesJson; }
    public void setRevealedHolesJson(String revealedHolesJson) { this.revealedHolesJson = revealedHolesJson; }
    public String getResultJson() { return resultJson; }
    public void setResultJson(String resultJson) { this.resultJson = resultJson; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }
    public LocalDateTime getEndedAt() { return endedAt; }
    public void setEndedAt(LocalDateTime endedAt) { this.endedAt = endedAt; }
}
