package com.course.holdem.history;

import java.time.LocalDateTime;

/** Row of hand_action. */
public class ActionRow {
    private Long id;
    private Long handId;
    private int seq;
    private String requestId;
    private String turnId;
    private int seat;
    private String street;
    private String actionType;
    private Long raiseTo;
    private long chipsPaid;
    private String source;
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getHandId() { return handId; }
    public void setHandId(Long handId) { this.handId = handId; }
    public int getSeq() { return seq; }
    public void setSeq(int seq) { this.seq = seq; }
    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public String getTurnId() { return turnId; }
    public void setTurnId(String turnId) { this.turnId = turnId; }
    public int getSeat() { return seat; }
    public void setSeat(int seat) { this.seat = seat; }
    public String getStreet() { return street; }
    public void setStreet(String street) { this.street = street; }
    public String getActionType() { return actionType; }
    public void setActionType(String actionType) { this.actionType = actionType; }
    public Long getRaiseTo() { return raiseTo; }
    public void setRaiseTo(Long raiseTo) { this.raiseTo = raiseTo; }
    public long getChipsPaid() { return chipsPaid; }
    public void setChipsPaid(long chipsPaid) { this.chipsPaid = chipsPaid; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
