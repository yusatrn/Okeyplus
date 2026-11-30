package com.okeyplus.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Official Turkish 101 Okey scoring and penalty engine.
 * Lower score is better!
 *
 * Finish bonuses & multipliers:
 * - NORMAL finish: winner -101, losers 1x (unopened +202, opened = hand sum)
 * - OKEY_DISCARD / PAIR_FINISH / ELDEN_FINISH: winner -202, losers 2x (unopened +404)
 * - ELDEN_OKEY_FINISH / PAIR_OKEY_FINISH: winner -404, losers 4x (unopened +808)
 * - Okey left in an opened loser's hand = 101 points each
 * - Loser who opened by PAIRS has their remaining hand penalty doubled (2x)
 * - In-round penalties (+101 for işlek discard, mid-game Okey discard, or failed side-tile open)
 *   are added to that player's round total.
 */
public final class ScoringEngine {

    public static final int UNOPENED_PENALTY = 202;
    public static final int OKEY_IN_HAND_PENALTY = 101;
    public static final int RULE_VIOLATION_PENALTY = 101;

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
            case ELDEN_OKEY_FINISH, PAIR_OKEY_FINISH -> 4;
        };

        int winnerBonus = switch (finishType) {
            case NORMAL -> -101;
            case OKEY_DISCARD, PAIR_FINISH, ELDEN_FINISH -> -202;
            case ELDEN_OKEY_FINISH, PAIR_OKEY_FINISH -> -404;
            case DECK_EMPTY -> 0;
        };

        List<RoundSummary.PlayerRoundScore> scores = new ArrayList<>();

        for (PlayerState p : state.getPlayers()) {
            int penalty;
            String note;

            if (finishType != FinishType.DECK_EMPTY && p.getSeat() == winnerSeat) {
                penalty = winnerBonus + p.getInRoundPenalty();
                note = switch (finishType) {
                    case NORMAL -> "Elini bitirdi (-101)";
                    case OKEY_DISCARD -> "Okey atarak bitirdi (-202)";
                    case PAIR_FINISH -> "Çiftten bitirdi (-202)";
                    case ELDEN_FINISH -> "Elden bitirdi (-202)";
                    case ELDEN_OKEY_FINISH -> "Elden Okey ile bitirdi (-404)";
                    case PAIR_OKEY_FINISH -> "Çiftten Okey ile bitirdi (-404)";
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
                penalty = (base * finishMultiplier * pairMult) + p.getInRoundPenalty();

                if (pairMult > 1) {
                    note += " ×2 (Çift)";
                }
                if (finishMultiplier > 1) {
                    note += " ×" + finishMultiplier + " (Özel bitiş)";
                }
            }

            if (p.getInRoundPenalty() > 0) {
                note += " +" + p.getInRoundPenalty() + " (El içi ceza)";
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
