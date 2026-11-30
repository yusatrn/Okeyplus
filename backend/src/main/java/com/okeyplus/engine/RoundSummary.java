package com.okeyplus.engine;

import java.util.List;

/**
 * Detailed end-of-round penalty breakdown for the scoreboard UI and match history.
 */
public record RoundSummary(
        int roundNumber,
        int winnerSeat,
        String winnerUsername,
        FinishType finishType,
        List<PlayerRoundScore> scores
) {
    public record PlayerRoundScore(
            int seat,
            String username,
            String avatar,
            boolean opened,
            boolean openedByPairs,
            int remainingTilesCount,
            int roundPenalty,
            int cumulativeScore,
            String note
    ) {
    }
}
