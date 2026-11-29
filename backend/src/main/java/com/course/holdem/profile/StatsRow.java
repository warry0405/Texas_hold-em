package com.course.holdem.profile;

/** Aggregated row from match_player joined with finished matches. */
public class StatsRow {
    private String mode;
    private long played;
    private long wins;
    private long losses;

    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public long getPlayed() { return played; }
    public void setPlayed(long played) { this.played = played; }
    public long getWins() { return wins; }
    public void setWins(long wins) { this.wins = wins; }
    public long getLosses() { return losses; }
    public void setLosses(long losses) { this.losses = losses; }
}
