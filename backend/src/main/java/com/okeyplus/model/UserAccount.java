package com.okeyplus.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "user_accounts")
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String username;

    @Column(nullable = false, length = 64)
    private String avatar = "crown";

    @Column(nullable = false)
    private long chips = 5000L;

    @Column(nullable = false)
    private int wins = 0;

    @Column(nullable = false)
    private int losses = 0;

    @Column(nullable = false)
    private int gamesPlayed = 0;

    @Column(nullable = false)
    private int bestScore = 0;

    @Column(nullable = false)
    private int dailyRewardStreak = 0;

    private LocalDate lastDailyClaimDate;

    @Column(nullable = false, length = 24)
    private String tableTheme = "emerald"; // emerald, walnut, midnight

    @Column(nullable = false, length = 24)
    private String tileTheme = "ivory"; // ivory, wood, obsidian

    @Column(nullable = false)
    private boolean soundEnabled = true;

    @Column(nullable = false)
    private boolean darkMode = true;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public UserAccount() {
    }

    public UserAccount(String username, String avatar) {
        this.username = username;
        this.avatar = avatar != null && !avatar.isBlank() ? avatar : "crown";
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }

    public long getChips() { return chips; }
    public void setChips(long chips) { this.chips = chips; }

    public int getWins() { return wins; }
    public void setWins(int wins) { this.wins = wins; }

    public int getLosses() { return losses; }
    public void setLosses(int losses) { this.losses = losses; }

    public int getGamesPlayed() { return gamesPlayed; }
    public void setGamesPlayed(int gamesPlayed) { this.gamesPlayed = gamesPlayed; }

    public int getBestScore() { return bestScore; }
    public void setBestScore(int bestScore) { this.bestScore = bestScore; }

    public int getDailyRewardStreak() { return dailyRewardStreak; }
    public void setDailyRewardStreak(int dailyRewardStreak) { this.dailyRewardStreak = dailyRewardStreak; }

    public LocalDate getLastDailyClaimDate() { return lastDailyClaimDate; }
    public void setLastDailyClaimDate(LocalDate lastDailyClaimDate) { this.lastDailyClaimDate = lastDailyClaimDate; }

    public String getTableTheme() { return tableTheme; }
    public void setTableTheme(String tableTheme) { this.tableTheme = tableTheme; }

    public String getTileTheme() { return tileTheme; }
    public void setTileTheme(String tileTheme) { this.tileTheme = tileTheme; }

    public boolean isSoundEnabled() { return soundEnabled; }
    public void setSoundEnabled(boolean soundEnabled) { this.soundEnabled = soundEnabled; }

    public boolean isDarkMode() { return darkMode; }
    public void setDarkMode(boolean darkMode) { this.darkMode = darkMode; }

    public Instant getCreatedAt() { return createdAt; }
}
