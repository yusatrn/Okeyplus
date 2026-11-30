package com.okeyplus.engine;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OkeyGameEngineRulesTest {

    private GameState setupControlledState(List<Tile> seat0Hand) {
        GameState state = TileDeckAndDealingTest.createFourPlayerState();
        state.setRoundNumber(1);
        state.setTurnNumber(1);
        state.setIndicatorTile(Tile.normal(100, TileColor.BLUE, 6));
        state.setOkeyColor(TileColor.BLUE);
        state.setOkeyNumber(7);
        state.setCurrentSeat(0);
        state.setPhase(TurnPhase.PLAY_OR_DISCARD);
        state.getPlayer(0).setHand(new ArrayList<>(seat0Hand));
        state.getPlayer(1).setHand(new ArrayList<>(List.of(Tile.normal(80, TileColor.RED, 2))));
        state.getPlayer(2).setHand(new ArrayList<>(List.of(Tile.normal(81, TileColor.RED, 3))));
        state.getPlayer(3).setHand(new ArrayList<>(List.of(Tile.normal(82, TileColor.RED, 4))));
        state.setDeck(new ArrayList<>(List.of(Tile.normal(90, TileColor.YELLOW, 5), Tile.normal(91, TileColor.YELLOW, 6))));
        return state;
    }

    @Test
    void enforcesMinimum101ToOpenAndAllowsLayOffAfterOpening() {
        OkeyGameEngine engine = new OkeyGameEngine();
        // Melds:
        // RED 10-11-12-13 = 46
        // BLACK 10-11-12 = 33
        // GROUP 8 (RED, BLUE, YELLOW) = 24 -> Total = 103 >= 101!
        // Plus extra tiles: BLACK 13 (for lay-off), YELLOW 2 (for discard)
        List<Tile> hand = List.of(
                Tile.normal(1, TileColor.RED, 10),
                Tile.normal(2, TileColor.RED, 11),
                Tile.normal(3, TileColor.RED, 12),
                Tile.normal(4, TileColor.RED, 13),
                Tile.normal(5, TileColor.BLACK, 10),
                Tile.normal(6, TileColor.BLACK, 11),
                Tile.normal(7, TileColor.BLACK, 12),
                Tile.normal(8, TileColor.RED, 8),
                Tile.normal(9, TileColor.BLUE, 8),
                Tile.normal(10, TileColor.YELLOW, 8),
                Tile.normal(11, TileColor.BLACK, 13),
                Tile.normal(12, TileColor.YELLOW, 2)
        );
        GameState state = setupControlledState(hand);

        // Attempt to open with only 46 + 33 = 79 (< 101) -> must fail!
        assertThrows(IllegalArgumentException.class, () ->
                engine.openMelds(state, 0, List.of(List.of(1, 2, 3, 4), List.of(5, 6, 7))));
        assertFalse(state.getPlayer(0).isOpened());

        // Attempt to lay off before opening -> must fail!
        assertThrows(IllegalStateException.class, () ->
                engine.layOffTile(state, 0, 11, "M-nonexistent"));

        // Open with 103 points -> succeeds!
        List<Meld> opened = engine.openMelds(state, 0, List.of(
                List.of(1, 2, 3, 4),
                List.of(5, 6, 7),
                List.of(8, 9, 10)
        ));
        assertTrue(state.getPlayer(0).isOpened());
        assertEquals(103, state.getPlayer(0).getOpenPoints());
        assertEquals(3, state.getTableMelds().size());
        assertEquals(2, state.getPlayer(0).getHand().size());

        // Lay off BLACK 13 onto BLACK 10-11-12 -> succeeds!
        Meld blackRun = opened.get(1);
        engine.layOffTile(state, 0, 11, blackRun.getId());
        assertEquals(4, blackRun.getTiles().size());
        assertEquals(46, blackRun.getPointValue());
        assertEquals(1, state.getPlayer(0).getHand().size());

        // Discard last tile YELLOW 2 -> Elden Finish! (opened and finished on same turn 1)
        engine.discardTile(state, 0, 12);
        assertEquals(TurnPhase.ROUND_OVER, state.getPhase());
        assertEquals(FinishType.ELDEN_FINISH, state.getLastRoundSummary().finishType());
        assertEquals(-202, state.getPlayer(0).getRoundPenalty());
        // Unopened opponents get 202 * 2 = 404!
        assertEquals(404, state.getPlayer(1).getRoundPenalty());
    }

    @Test
    void enforcesMinimum5PairsToOpenByPairs() {
        OkeyGameEngine engine = new OkeyGameEngine();
        List<Tile> hand = List.of(
                Tile.normal(1, TileColor.RED, 2), Tile.normal(2, TileColor.RED, 2),
                Tile.normal(3, TileColor.BLUE, 4), Tile.normal(4, TileColor.BLUE, 4),
                Tile.normal(5, TileColor.BLACK, 6), Tile.normal(6, TileColor.BLACK, 6),
                Tile.normal(7, TileColor.YELLOW, 9), Tile.normal(8, TileColor.YELLOW, 9),
                Tile.normal(9, TileColor.RED, 12), Tile.normal(10, TileColor.RED, 12),
                Tile.normal(11, TileColor.BLACK, 3)
        );
        GameState state = setupControlledState(hand);

        // 4 pairs must fail
        assertThrows(IllegalArgumentException.class, () -> engine.openPairs(state, 0, List.of(
                List.of(1, 2), List.of(3, 4), List.of(5, 6), List.of(7, 8)
        )));

        // 5 pairs must succeed
        engine.openPairs(state, 0, List.of(
                List.of(1, 2), List.of(3, 4), List.of(5, 6), List.of(7, 8), List.of(9, 10)
        ));
        assertTrue(state.getPlayer(0).isOpened());
        assertTrue(state.getPlayer(0).isOpenedByPairs());
        assertEquals(5, state.getTableMelds().size());

        // Discard final tile -> PAIR_FINISH (-202, 2x opponents)
        engine.discardTile(state, 0, 11);
        assertEquals(FinishType.PAIR_FINISH, state.getLastRoundSummary().finishType());
        assertEquals(-202, state.getPlayer(0).getRoundPenalty());
        assertEquals(404, state.getPlayer(1).getRoundPenalty());
    }

    @Test
    void takingDiscardBeforeOpeningRequiresOpeningOrReturning() {
        OkeyGameEngine engine = new OkeyGameEngine();
        GameState state = setupControlledState(List.of(Tile.normal(1, TileColor.RED, 5)));
        state.setPhase(TurnPhase.DRAW);
        state.getPlayer(3).getDiscardPile().add(Tile.normal(50, TileColor.YELLOW, 11));

        // Seat 0 takes seat 3's discard
        engine.drawFromDiscard(state, 0);
        assertTrue(state.isMustOpenBecauseTookDiscard());
        assertEquals(2, state.getPlayer(0).getHand().size());

        // Cannot discard without opening first
        assertThrows(IllegalStateException.class, () -> engine.discardTile(state, 0, 1));

        // Can return taken discard and draw from center deck instead
        engine.returnTakenDiscard(state, 0);
        assertEquals(TurnPhase.DRAW, state.getPhase());
        assertFalse(state.isMustOpenBecauseTookDiscard());
        assertEquals(1, state.getPlayer(3).getDiscardPile().size());

        engine.drawFromDeck(state, 0);
        assertEquals(TurnPhase.PLAY_OR_DISCARD, state.getPhase());
        engine.discardTile(state, 0, 1);
        assertEquals(1, state.getCurrentSeat());
        assertEquals(TurnPhase.DRAW, state.getPhase());
    }

    @Test
    void rejectsOutOfTurnAndCheatingTileIds() {
        OkeyGameEngine engine = new OkeyGameEngine();
        GameState state = setupControlledState(List.of(Tile.normal(1, TileColor.RED, 5)));

        // Seat 1 trying to act on seat 0's turn
        assertThrows(IllegalStateException.class, () -> engine.discardTile(state, 1, 80));

        // Seat 0 trying to discard a tile they do not hold
        assertThrows(IllegalArgumentException.class, () -> engine.discardTile(state, 0, 999));
    }
}
