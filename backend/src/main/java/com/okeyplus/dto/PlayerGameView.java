package com.okeyplus.dto;

import com.okeyplus.engine.*;

import java.util.List;

/**
 * Sanitized per-player view of the GameState.
 * Never exposes opponents' private hands (anti-cheat).
 */
public record PlayerGameView(
        String roomCode,
        String roomName,
        boolean privateRoom,
        boolean katlamali,
        int minOpenPoints,
        int minOpenPairs,
        int betAmount,
        int maxRounds,
        int roundNumber,
        int turnNumber,
        int viewerSeat,
        int currentSeat,
        TurnPhase phase,
        long turnDeadlineMs,
        int deckCount,
        Tile indicatorTile,
        TileColor okeyColor,
        int okeyNumber,
        List<Tile> myHand,
        boolean mustOpenBecauseTookDiscard,
        Tile takenDiscardTile,
        List<Meld> tableMelds,
        List<SeatPublicView> players,
        List<String> moveLog,
        RoundSummary lastRoundSummary,
        List<RoundSummary> roundHistory
) {
    public record SeatPublicView(
            int seat,
            String username,
            String avatar,
            boolean bot,
            BotDifficulty botDifficulty,
            boolean connected,
            int tileCount,
            boolean opened,
            boolean openedByPairs,
            int openPoints,
            int inRoundPenalty,
            int roundPenalty,
            int totalScore,
            Tile lastDiscard,
            int discardCount
    ) {
    }

    public static PlayerGameView from(GameState state, int viewerSeat) {
        List<Tile> myHand = (viewerSeat >= 0 && viewerSeat < state.getPlayers().size())
                ? List.copyOf(state.getPlayer(viewerSeat).getHand())
                : List.of();

        List<SeatPublicView> publicPlayers = state.getPlayers().stream()
                .map(p -> new SeatPublicView(
                        p.getSeat(),
                        p.getUsername(),
                        p.getAvatar(),
                        p.isBot(),
                        p.getBotDifficulty(),
                        p.isConnected(),
                        p.getHand().size(),
                        p.isOpened(),
                        p.isOpenedByPairs(),
                        p.getOpenPoints(),
                        p.getInRoundPenalty(),
                        p.getRoundPenalty(),
                        p.getTotalScore(),
                        p.peekLastDiscard(),
                        p.getDiscardPile().size()
                ))
                .toList();

        return new PlayerGameView(
                state.getRoomCode(),
                state.getRoomName(),
                state.isPrivateRoom(),
                state.isKatlamali(),
                state.getMinOpenPoints(),
                state.getMinOpenPairs(),
                state.getBetAmount(),
                state.getMaxRounds(),
                state.getRoundNumber(),
                state.getTurnNumber(),
                viewerSeat,
                state.getCurrentSeat(),
                state.getPhase(),
                state.getTurnDeadlineMs(),
                state.getDeck().size(),
                state.getIndicatorTile(),
                state.getOkeyColor(),
                state.getOkeyNumber(),
                myHand,
                state.isMustOpenBecauseTookDiscard() && state.getCurrentSeat() == viewerSeat,
                state.getCurrentSeat() == viewerSeat ? state.getTakenDiscardTile() : null,
                List.copyOf(state.getTableMelds()),
                publicPlayers,
                List.copyOf(state.getMoveLog()),
                state.getLastRoundSummary(),
                List.copyOf(state.getRoundHistory())
        );
    }
}
