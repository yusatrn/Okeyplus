package com.okeyplus.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Full authoritative state of a 101 Okey table/room.
 */
public class GameState {
    private String roomCode;
    private String roomName;
    private boolean privateRoom;
    private boolean katlamali = false;
    private int minOpenPoints = OkeyGameEngine.MIN_OPEN_POINTS;
    private int minOpenPairs = OkeyGameEngine.MIN_OPEN_PAIRS;
    private int betAmount;
    private int maxRounds;
    private int roundNumber;
    private int turnNumber;

    private List<PlayerState> players = new ArrayList<>();
    private List<Tile> deck = new ArrayList<>();
    private Tile indicatorTile;
    private TileColor okeyColor;
    private int okeyNumber;

    private List<Meld> tableMelds = new ArrayList<>();

    private int dealerSeat;
    private int currentSeat;
    private TurnPhase phase = TurnPhase.WAITING_FOR_PLAYERS;
    private long turnDeadlineMs;

    // Tracks if current player took the previous player's discard this turn
    private Tile takenDiscardTile;
    private int takenDiscardFromSeat = -1;
    private boolean mustOpenBecauseTookDiscard;

    private List<String> moveLog = new ArrayList<>();
    private RoundSummary lastRoundSummary;
    private List<RoundSummary> roundHistory = new ArrayList<>();

    public GameState() {
    }

    public GameState(String roomCode, String roomName, boolean privateRoom, int betAmount, int maxRounds) {
        this.roomCode = roomCode;
        this.roomName = roomName;
        this.privateRoom = privateRoom;
        this.betAmount = betAmount;
        this.maxRounds = Math.max(1, maxRounds);
    }

    public PlayerState getPlayer(int seat) {
        return players.get(seat);
    }

    public PlayerState getCurrentPlayer() {
        return players.get(currentSeat);
    }

    public int getPreviousSeat(int seat) {
        return (seat + 3) % 4;
    }

    public int getNextSeat(int seat) {
        return (seat + 1) % 4;
    }

    public void addLog(String message) {
        moveLog.add(message);
        if (moveLog.size() > 60) {
            moveLog.remove(0);
        }
    }

    public String getRoomCode() { return roomCode; }
    public void setRoomCode(String roomCode) { this.roomCode = roomCode; }

    public String getRoomName() { return roomName; }
    public void setRoomName(String roomName) { this.roomName = roomName; }

    public boolean isPrivateRoom() { return privateRoom; }
    public void setPrivateRoom(boolean privateRoom) { this.privateRoom = privateRoom; }

    public boolean isKatlamali() { return katlamali; }
    public void setKatlamali(boolean katlamali) { this.katlamali = katlamali; }

    public int getMinOpenPoints() { return minOpenPoints; }
    public void setMinOpenPoints(int minOpenPoints) { this.minOpenPoints = minOpenPoints; }

    public int getMinOpenPairs() { return minOpenPairs; }
    public void setMinOpenPairs(int minOpenPairs) { this.minOpenPairs = minOpenPairs; }

    public int getBetAmount() { return betAmount; }
    public void setBetAmount(int betAmount) { this.betAmount = betAmount; }

    public int getMaxRounds() { return maxRounds; }
    public void setMaxRounds(int maxRounds) { this.maxRounds = maxRounds; }

    public int getRoundNumber() { return roundNumber; }
    public void setRoundNumber(int roundNumber) { this.roundNumber = roundNumber; }

    public int getTurnNumber() { return turnNumber; }
    public void setTurnNumber(int turnNumber) { this.turnNumber = turnNumber; }

    public List<PlayerState> getPlayers() { return players; }
    public void setPlayers(List<PlayerState> players) { this.players = players; }

    public List<Tile> getDeck() { return deck; }
    public void setDeck(List<Tile> deck) { this.deck = deck; }

    public Tile getIndicatorTile() { return indicatorTile; }
    public void setIndicatorTile(Tile indicatorTile) { this.indicatorTile = indicatorTile; }

    public TileColor getOkeyColor() { return okeyColor; }
    public void setOkeyColor(TileColor okeyColor) { this.okeyColor = okeyColor; }

    public int getOkeyNumber() { return okeyNumber; }
    public void setOkeyNumber(int okeyNumber) { this.okeyNumber = okeyNumber; }

    public List<Meld> getTableMelds() { return tableMelds; }
    public void setTableMelds(List<Meld> tableMelds) { this.tableMelds = tableMelds; }

    public int getDealerSeat() { return dealerSeat; }
    public void setDealerSeat(int dealerSeat) { this.dealerSeat = dealerSeat; }

    public int getCurrentSeat() { return currentSeat; }
    public void setCurrentSeat(int currentSeat) { this.currentSeat = currentSeat; }

    public TurnPhase getPhase() { return phase; }
    public void setPhase(TurnPhase phase) { this.phase = phase; }

    public long getTurnDeadlineMs() { return turnDeadlineMs; }
    public void setTurnDeadlineMs(long turnDeadlineMs) { this.turnDeadlineMs = turnDeadlineMs; }

    public Tile getTakenDiscardTile() { return takenDiscardTile; }
    public void setTakenDiscardTile(Tile takenDiscardTile) { this.takenDiscardTile = takenDiscardTile; }

    public int getTakenDiscardFromSeat() { return takenDiscardFromSeat; }
    public void setTakenDiscardFromSeat(int takenDiscardFromSeat) { this.takenDiscardFromSeat = takenDiscardFromSeat; }

    public boolean isMustOpenBecauseTookDiscard() { return mustOpenBecauseTookDiscard; }
    public void setMustOpenBecauseTookDiscard(boolean mustOpenBecauseTookDiscard) { this.mustOpenBecauseTookDiscard = mustOpenBecauseTookDiscard; }

    public List<String> getMoveLog() { return moveLog; }
    public void setMoveLog(List<String> moveLog) { this.moveLog = moveLog; }

    public RoundSummary getLastRoundSummary() { return lastRoundSummary; }
    public void setLastRoundSummary(RoundSummary lastRoundSummary) { this.lastRoundSummary = lastRoundSummary; }

    public List<RoundSummary> getRoundHistory() { return roundHistory; }
    public void setRoundHistory(List<RoundSummary> roundHistory) { this.roundHistory = roundHistory; }
}
