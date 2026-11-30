package com.okeyplus.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Classic Turkish 101 Okey scoring and penalty engine.
 * Lower score is better!
 *
 * Rules:
 * - Winner bonus:
 *   - NORMAL finish: -101
 *   - OKEY_DISCARD / PAIR_FINISH / ELDEN_FINISH: -202
 *   - ELDEN_OKEY_FINISH: -404
 * - Loser penalties:
 *   - Unopened hand: 202 base penalty
 *   - Opened hand: sum of remaining tiles in hand (Okey left in hand = 101 points)
 *   - Multipliers:
 *     - OKEY_DISCARD, PAIR_FINISH, ELDEN_FINISH -> 2x loser penalties
 *     - ELDEN_OKEY_FINISH -> 4x loser penalties
 *     - If a loser opened by PAIRS (Çift), their remaining hand penalty is doubled (2x)
 */
public final class ScoringEngine {

    public static final int UNOPENED_PENALTY = 202;
    public static final int OKEY_IN_HAND_PENALTY = 101;

    private ScoringEngine() {
    }

    public static int calculateHandPenalty(List<Tile> hand, TileColor okeyColor, int okeyNumber) {
        int sum = 0;
        for (Tile t : hand) {
            if (t.isOkey(okeyColor, okeyNumber)) {
                sum += OKEY_IN_HAND_PENALTY;
            } else {
                sum += t.effectiveNumber(okeyNumber);
            }
        }
        return sum;
    }

    public static RoundSummary scoreRound(GameState state, int winnerSeat, FinishType finishType) {
        int finishMultiplier = switch (finishType) {
            case NORMAL, DECK_EMPTY -> 1;
            case OKEY_DISCARD, PAIR_FINISH, ELDEN_FINISH -> 2;
            case ELDEN_OKEY_FINISH -> 4;
        };

        int winnerBonus = switch (finishType) {
            case NORMAL -> -101;
            case OKEY_DISCARD, PAIR_FINISH, ELDEN_FINISH -> -202;
            case ELDEN_OKEY_FINISH -> -404;
            case DECK_EMPTY -> 0;
        };

        List<RoundSummary.PlayerRoundScore> scores = new ArrayList<>();

        for (PlayerState p : state.getPlayers()) {
            int penalty;
            String note;

            if (finishType != FinishType.DECK_EMPTY && p.getSeat() == winnerSeat) {
                penalty = winnerBonus;
                note = switch (finishType) {
                    case NORMAL -> "Elini bitirdi (-101)";
                    case OKEY_DISCARD -> "Okey atarak bitirdi (-202)";
                    case PAIR_FINISH -> "Çiftten bitirdi (-202)";
                    case ELDEN_FINISH -> "Elden bitirdi (-202)";
                    case ELDEN_OKEY_FINISH -> "Elden Okey ile bitirdi (-404)";
                    default -> "Kazandı";
                };
            } else {
                int base;
                if (!p.isOpened()) {
                    base = UNOPENED_PENALTY;
                    note = "Açmadı (202)";
                } else {
                    base = calculateHandPenalty(p.getHand(), state.getOkeyColor(), state.getOkeyNumber());
                    note = "Kalan taş: " + base;
                }

                int pairMult = (p.isOpened() && p.isOpenedByPairs()) ? 2 : 1;
                penalty = base * finishMultiplier * pairMult;

                if (pairMult > 1) {
                    note += " ×2 (Çift)";
                }
                if (finishMultiplier > 1) {
                    note += " ×" + finishMultiplier + " (Özel bitiş)";
                }
            }

            p.setRoundPenalty(penalty);
            p.setTotalScore(p.getTotalScore() + penalty);

            scores.add(new RoundSummary.PlayerRoundScore(
                    p.getSeat(),
                    p.getUsername(),
                    p.getAvatar(),
                    p.isOpened(),
                    p.isOpenedByPairs(),
                    p.getHand().size(),
                    penalty,
                    p.getTotalScore(),
                    note
            ));
        }

        int resolvedWinnerSeat = winnerSeat;
        if (finishType == FinishType.DECK_EMPTY) {
            resolvedWinnerSeat = state.getPlayers().stream()
                    .min(Comparator.comparingInt(PlayerState::getRoundPenalty))
                    .map(PlayerState::getSeat)
                    .orElse(0);
        }

        String winnerName = state.getPlayer(resolvedWinnerSeat).getUsername();
        return new RoundSummary(state.getRoundNumber(), resolvedWinnerSeat, winnerName, finishType, scores);
    }
}
