package com.okeyplus.engine;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class TileDeckAndDealingTest {

    @Test
    void fullDeckHas106TilesWithExactDistribution() {
        List<Tile> deck = OkeyGameEngine.createFullDeck();
        assertEquals(106, deck.size());

        long fakeJokers = deck.stream().filter(Tile::isFakeJoker).count();
        assertEquals(2, fakeJokers);

        Map<String, Integer> counts = new HashMap<>();
        Set<Integer> ids = new HashSet<>();
        for (Tile t : deck) {
            assertTrue(ids.add(t.getId()), "Tile IDs must be unique");
            if (!t.isFakeJoker()) {
                String key = t.getColor() + "-" + t.getNumber();
                counts.merge(key, 1, Integer::sum);
            }
        }
        assertEquals(52, counts.size()); // 4 colors * 13 numbers
        for (int count : counts.values()) {
            assertEquals(2, count, "Each color+number must appear exactly twice");
        }
    }

    @Test
    void startRoundDeals22ToStarterAnd21ToOthersWithValidIndicatorAndOkey() {
        OkeyGameEngine engine = new OkeyGameEngine();
        GameState state = createFourPlayerState();
        engine.startRound(state, new Random(42));

        assertEquals(TurnPhase.PLAY_OR_DISCARD, state.getPhase());
        assertEquals(0, state.getCurrentSeat());
        assertNotNull(state.getIndicatorTile());
        assertFalse(state.getIndicatorTile().isFakeJoker());

        int expectedOkeyNum = (state.getIndicatorTile().getNumber() % 13) + 1;
        assertEquals(state.getIndicatorTile().getColor(), state.getOkeyColor());
        assertEquals(expectedOkeyNum, state.getOkeyNumber());

        assertEquals(22, state.getPlayer(0).getHand().size());
        assertEquals(21, state.getPlayer(1).getHand().size());
        assertEquals(21, state.getPlayer(2).getHand().size());
        assertEquals(21, state.getPlayer(3).getHand().size());
        assertEquals(20, state.getDeck().size()); // 106 - 1 indicator - 85 dealt = 20

        // Verify zero duplicate tiles across indicator + all hands + deck
        Set<Integer> allIds = new HashSet<>();
        allIds.add(state.getIndicatorTile().getId());
        for (PlayerState p : state.getPlayers()) {
            for (Tile t : p.getHand()) {
                assertTrue(allIds.add(t.getId()));
            }
        }
        for (Tile t : state.getDeck()) {
            assertTrue(allIds.add(t.getId()));
        }
        assertEquals(106, allIds.size());
    }

    @Test
    void indicator13WrapsOkeyTo1() {
        // Test across seeds until we observe indicator 13
        OkeyGameEngine engine = new OkeyGameEngine();
        boolean found13 = false;
        for (int seed = 0; seed < 200; seed++) {
            GameState state = createFourPlayerState();
            engine.startRound(state, new Random(seed));
            if (state.getIndicatorTile().getNumber() == 13) {
                assertEquals(1, state.getOkeyNumber());
                assertEquals(state.getIndicatorTile().getColor(), state.getOkeyColor());
                found13 = true;
                break;
            }
        }
        assertTrue(found13, "Should verify 13 -> 1 Okey wrap");
    }

    static GameState createFourPlayerState() {
        GameState state = new GameState("TEST01", "Test Masa", false, 100, 3);
        state.getPlayers().add(new PlayerState(0, "p0", "Ahmet", "a1", false, null));
        state.getPlayers().add(new PlayerState(1, "p1", "Bot1", "b1", true, BotDifficulty.MEDIUM));
        state.getPlayers().add(new PlayerState(2, "p2", "Bot2", "b2", true, BotDifficulty.MEDIUM));
        state.getPlayers().add(new PlayerState(3, "p3", "Bot3", "b3", true, BotDifficulty.MEDIUM));
        return state;
    }
}
