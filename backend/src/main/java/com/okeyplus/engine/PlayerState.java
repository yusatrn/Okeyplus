package com.okeyplus.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-seat player state inside a 101 Okey game room.
 */
public class PlayerState {
    private int seat;
    private String playerId;
    private String username;
    private String avatar;
    private boolean bot;
    private BotDifficulty botDifficulty;
    private boolean connected = true;

    private List<Tile> hand = new ArrayList<>();
    private List<Tile> discardPile = new ArrayList<>();

    private boolean opened;
    private boolean openedByPairs;
    private int openedTurnNumber = -1;
    private int openPoints;

    private int inRoundPenalty;
    private int roundPenalty;
    private int totalScore;

    public PlayerState() {
    }

    public PlayerState(int seat, String playerId, String username, String avatar, boolean bot, BotDifficulty botDifficulty) {
        this.seat = seat;
        this.playerId = playerId;
        this.username = username;
        this.avatar = avatar;
        this.bot = bot;
        this.botDifficulty = botDifficulty;
        this.connected = true;
    }

    public void resetForNewRound() {
        this.hand.clear();
        this.discardPile.clear();
        this.opened = false;
        this.openedByPairs = false;
        this.openedTurnNumber = -1;
        this.openPoints = 0;
        this.inRoundPenalty = 0;
        this.roundPenalty = 0;
    }

    public void addInRoundPenalty(int penalty) {
        this.inRoundPenalty += penalty;
    }

    public int getInRoundPenalty() { return inRoundPenalty; }
    public void setInRoundPenalty(int inRoundPenalty) { this.inRoundPenalty = inRoundPenalty; }

    public Tile peekLastDiscard() {
        return discardPile.isEmpty() ? null : discardPile.get(discardPile.size() - 1);
    }

    public int getSeat() { return seat; }
    public void setSeat(int seat) { this.seat = seat; }

    public String getPlayerId() { return playerId; }
    public void setPlayerId(String playerId) { this.playerId = playerId; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }

    public boolean isBot() { return bot; }
    public void setBot(boolean bot) { this.bot = bot; }

    public BotDifficulty getBotDifficulty() { return botDifficulty; }
    public void setBotDifficulty(BotDifficulty botDifficulty) { this.botDifficulty = botDifficulty; }

    public boolean isConnected() { return connected; }
    public void setConnected(boolean connected) { this.connected = connected; }

    public List<Tile> getHand() { return hand; }
    public void setHand(List<Tile> hand) { this.hand = new ArrayList<>(hand); }

    public List<Tile> getDiscardPile() { return discardPile; }
    public void setDiscardPile(List<Tile> discardPile) { this.discardPile = new ArrayList<>(discardPile); }

    public boolean isOpened() { return opened; }
    public void setOpened(boolean opened) { this.opened = opened; }

    public boolean isOpenedByPairs() { return openedByPairs; }
    public void setOpenedByPairs(boolean openedByPairs) { this.openedByPairs = openedByPairs; }

    public int getOpenedTurnNumber() { return openedTurnNumber; }
    public void setOpenedTurnNumber(int openedTurnNumber) { this.openedTurnNumber = openedTurnNumber; }

    public int getOpenPoints() { return openPoints; }
    public void setOpenPoints(int openPoints) { this.openPoints = openPoints; }

    public int getRoundPenalty() { return roundPenalty; }
    public void setRoundPenalty(int roundPenalty) { this.roundPenalty = roundPenalty; }

    public int getTotalScore() { return totalScore; }
    public void setTotalScore(int totalScore) { this.totalScore = totalScore; }
}
