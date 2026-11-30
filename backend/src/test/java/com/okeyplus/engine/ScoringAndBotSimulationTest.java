package com.okeyplus.engine;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ScoringAndBotSimulationTest {

    @Test
    void classic101ScoringCoversNormalOkeyPairAndOkeyInHandPenalties() {
        GameState state = TileDeckAndDealingTest.createFourPlayerState();
        state.setRoundNumber(1);
        state.setOkeyColor(TileColor.RED);
        state.setOkeyNumber(5);

        // Seat 0: winner
        state.getPlayer(0).setOpened(true);
        state.getPlayer(0).setHand(new ArrayList<>());

        // Seat 1: opened normally, remaining tiles: BLACK 10 + RED 5 (Okey = 101!) -> 111
        state.getPlayer(1).setOpened(true);
        state.getPlayer(1).setHand(new ArrayList<>(List.of(
                Tile.normal(1, TileColor.BLACK, 10),
                Tile.normal(2, TileColor.RED, 5) // Okey in hand = 101 penalty
        )));

        // Seat 2: unopened -> 202
        state.getPlayer(2).setOpened(false);
        state.getPlayer(2).setHand(new ArrayList<>(List.of(Tile.normal(3, TileColor.BLUE, 1))));

        // Seat 3: opened by pairs, remaining tiles: YELLOW 4 + YELLOW 6 = 10 -> x2 (pair loser) = 20
        state.getPlayer(3).setOpened(true);
        state.getPlayer(3).setOpenedByPairs(true);
        state.getPlayer(3).setHand(new ArrayList<>(List.of(
                Tile.normal(4, TileColor.YELLOW, 4),
                Tile.normal(5, TileColor.YELLOW, 6)
        )));

        RoundSummary normal = ScoringEngine.scoreRound(state, 0, FinishType.NORMAL);
        assertEquals(-101, normal.scores().get(0).roundPenalty());
        assertEquals(111, normal.scores().get(1).roundPenalty());
        assertEquals(202, normal.scores().get(2).roundPenalty());
        assertEquals(20, normal.scores().get(3).roundPenalty());

        // Now test OKEY_DISCARD finish (2x all losers, -202 winner)
        RoundSummary okeyFinish = ScoringEngine.scoreRound(state, 0, FinishType.OKEY_DISCARD);
        assertEquals(-202, okeyFinish.scores().get(0).roundPenalty());
        assertEquals(222, okeyFinish.scores().get(1).roundPenalty());
        assertEquals(404, okeyFinish.scores().get(2).roundPenalty());
        assertEquals(40, okeyFinish.scores().get(3).roundPenalty());

        // Test PAIR_OKEY_FINISH (4x all losers, -404 winner) + mid-round +101 penalty on seat 2
        state.getPlayer(2).addInRoundPenalty(101);
        RoundSummary pairOkeyFinish = ScoringEngine.scoreRound(state, 0, FinishType.PAIR_OKEY_FINISH);
        assertEquals(-404, pairOkeyFinish.scores().get(0).roundPenalty());
        assertEquals(444, pairOkeyFinish.scores().get(1).roundPenalty());
        assertEquals(808 + 101, pairOkeyFinish.scores().get(2).roundPenalty());
        assertEquals(80, pairOkeyFinish.scores().get(3).roundPenalty());
    }

    @Test
    void fourBotsCompleteFullMultiRoundGameWithoutErrors() {
        OkeyGameEngine engine = new OkeyGameEngine();
        BotAI botAI = new BotAI(engine, new Random(123));

        GameState state = new GameState("SIM01", "Bot Arena", false, 250, 3);
        state.getPlayers().add(new PlayerState(0, "b0", "Kolay Bot", "a1", true, BotDifficulty.EASY));
        state.getPlayers().add(new PlayerState(1, "b1", "Orta Bot", "a2", true, BotDifficulty.MEDIUM));
        state.getPlayers().add(new PlayerState(2, "b2", "Zor Bot", "a3", true, BotDifficulty.HARD));
        state.getPlayers().add(new PlayerState(3, "b3", "Usta Bot", "a4", true, BotDifficulty.HARD));

        for (int round = 1; round <= 3; round++) {
            engine.startRound(state, new Random(100 + round));
            int safetyTurns = 0;
            while (state.getPhase() == TurnPhase.DRAW || state.getPhase() == TurnPhase.PLAY_OR_DISCARD) {
                botAI.playTurn(state);
                safetyTurns++;
                assertTrue(safetyTurns < 200, "Round should finish within 200 turns");
            }
            assertNotNull(state.getLastRoundSummary());
            if (round < 3) {
                assertEquals(TurnPhase.ROUND_OVER, state.getPhase());
            } else {
                assertEquals(TurnPhase.GAME_OVER, state.getPhase());
            }
        }
        assertEquals(3, state.getRoundHistory().size());
    }

    @Test
    void findBestMeldPlanUsesBothOkeysWhenHoldingTwoOkeys() {
        TileColor okeyColor = TileColor.BLUE;
        int okeyNum = 7;

        // Hand has TWO Okeys (BLUE 7 #1 and #2) plus two 2-tile pairs for separate melds
        // RED 11 + RED 12 + Okey1 = 36 (11-12-13), BLACK 10 + BLACK 11 + Okey2 = 33 (10-11-12) -> total 69
        List<Tile> handTwoSeparate = List.of(
                Tile.normal(1, TileColor.RED, 11),
                Tile.normal(2, TileColor.RED, 12),
                Tile.normal(3, TileColor.BLACK, 10),
                Tile.normal(4, TileColor.BLACK, 11),
                Tile.normal(50, TileColor.BLUE, 7), // Okey 1
                Tile.normal(51, TileColor.BLUE, 7)  // Okey 2
        );
        BotAI.MeldPlan plan = BotAI.findBestMeldPlan(handTwoSeparate, okeyColor, okeyNum, true);
        assertEquals(2, plan.melds().size());
        assertEquals(69, plan.totalPoints());

        // Hand has single YELLOW 13 + TWO Okeys -> 13-13-13 = 39 points
        List<Tile> handSinglePlusTwoOkeys = List.of(
                Tile.normal(10, TileColor.YELLOW, 13),
                Tile.normal(50, TileColor.BLUE, 7),
                Tile.normal(51, TileColor.BLUE, 7)
        );
        BotAI.MeldPlan twoOkeyMeld = BotAI.findBestMeldPlan(handSinglePlusTwoOkeys, okeyColor, okeyNum, true);
        assertEquals(1, twoOkeyMeld.melds().size());
        assertEquals(39, twoOkeyMeld.totalPoints());
    }
}
