package com.okeyplus.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "match_history")
public class MatchHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 16)
    private String roomCode;

    @Column(nullable = false, length = 32)
    private String winnerUsername;

    @Column(nullable = false, length = 32)
    private String finishType;

    @Column(nullable = false)
    private int betAmount;

    @Column(nullable = false, length = 2000)
    private String participants; // comma-separated usernames

    @Column(nullable = false, length = 4000)
    private String scoresSummary;

    @Column(nullable = false)
    private Instant playedAt = Instant.now();

    public MatchHistory() {
    }

    public MatchHistory(String roomCode, String winnerUsername, String finishType, int betAmount,
                        String participants, String scoresSummary) {
        this.roomCode = roomCode;
        this.winnerUsername = winnerUsername;
        this.finishType = finishType;
        this.betAmount = betAmount;
        this.participants = participants;
        this.scoresSummary = scoresSummary;
    }

    public Long getId() { return id; }
    public String getRoomCode() { return roomCode; }
    public String getWinnerUsername() { return winnerUsername; }
    public String getFinishType() { return finishType; }
    public int getBetAmount() { return betAmount; }
    public String getParticipants() { return participants; }
    public String getScoresSummary() { return scoresSummary; }
    public Instant getPlayedAt() { return playedAt; }
}
