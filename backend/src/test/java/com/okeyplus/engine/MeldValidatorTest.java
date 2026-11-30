package com.okeyplus.engine;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class MeldValidatorTest {

    // Okey is BLUE 7 for all tests in this class
    private static final TileColor OKEY_COLOR = TileColor.BLUE;
    private static final int OKEY_NUM = 7;

    @Test
    void validatesStandardRunsAndRejects12131WrapAround() {
        var res = MeldValidator.validateRun(List.of(
                Tile.normal(1, TileColor.RED, 4),
                Tile.normal(2, TileColor.RED, 5),
                Tile.normal(3, TileColor.RED, 6)
        ), OKEY_COLOR, OKEY_NUM);
        assertTrue(res.valid());
        assertEquals(MeldType.RUN, res.type());
        assertEquals(15, res.pointValue());

        // 1-2-3 and 11-12-13 are valid
        var lowRun = MeldValidator.validateRun(List.of(
                Tile.normal(10, TileColor.YELLOW, 1),
                Tile.normal(11, TileColor.YELLOW, 2),
                Tile.normal(12, TileColor.YELLOW, 3)
        ), OKEY_COLOR, OKEY_NUM);
        assertTrue(lowRun.valid());
        assertEquals(6, lowRun.pointValue());

        var highRun = MeldValidator.validateRun(List.of(
                Tile.normal(13, TileColor.BLACK, 11),
                Tile.normal(14, TileColor.BLACK, 12),
                Tile.normal(15, TileColor.BLACK, 13)
        ), OKEY_COLOR, OKEY_NUM);
        assertTrue(highRun.valid());
        assertEquals(36, highRun.pointValue());

        // Official Turkish 101 Okey: 12-13-1 is STRICTLY INVALID!
        var wrap12131 = MeldValidator.validateRun(List.of(
                Tile.normal(4, TileColor.BLACK, 12),
                Tile.normal(5, TileColor.BLACK, 13),
                Tile.normal(6, TileColor.BLACK, 1)
        ), OKEY_COLOR, OKEY_NUM);
        assertFalse(wrap12131.valid());

        var wrap1112131 = MeldValidator.validateRun(List.of(
                Tile.normal(16, TileColor.BLACK, 11),
                Tile.normal(17, TileColor.BLACK, 12),
                Tile.normal(18, TileColor.BLACK, 13),
                Tile.normal(19, TileColor.BLACK, 1)
        ), OKEY_COLOR, OKEY_NUM);
        assertFalse(wrap1112131.valid());

        // 13-1-2 must also be invalid
        var invalidWrap = MeldValidator.validateRun(List.of(
                Tile.normal(7, TileColor.BLACK, 13),
                Tile.normal(8, TileColor.BLACK, 1),
                Tile.normal(9, TileColor.BLACK, 2)
        ), OKEY_COLOR, OKEY_NUM);
        assertFalse(invalidWrap.valid());
    }

    @Test
    void okeyInRunChoosesHighestPointPlacement() {
        // RED 5, RED 6, BLUE 7 (Okey) -> can be 4-5-6 (15) or 5-6-7 (18); must pick 18!
        var res = MeldValidator.validateRun(List.of(
                Tile.normal(1, TileColor.RED, 5),
                Tile.normal(2, TileColor.RED, 6),
                Tile.normal(3, TileColor.BLUE, 7) // Okey
        ), OKEY_COLOR, OKEY_NUM);
        assertTrue(res.valid());
        assertEquals(18, res.pointValue());
    }

    @Test
    void fakeJokerActsAsOkeyFaceValueNotWildcard() {
        // Fake joker acts strictly as BLUE 7
        var validWithFake = MeldValidator.validateRun(List.of(
                Tile.normal(1, TileColor.BLUE, 6),
                Tile.fakeJoker(105),
                Tile.normal(2, TileColor.BLUE, 8)
        ), OKEY_COLOR, OKEY_NUM);
        assertTrue(validWithFake.valid());
        assertEquals(21, validWithFake.pointValue());

        // Fake joker CANNOT act as RED 5
        var invalidWithFake = MeldValidator.validateRun(List.of(
                Tile.normal(3, TileColor.RED, 4),
                Tile.fakeJoker(105),
                Tile.normal(4, TileColor.RED, 6)
        ), OKEY_COLOR, OKEY_NUM);
        assertFalse(invalidWithFake.valid());
    }

    @Test
    void validatesGroupsAndRejectsDuplicateColors() {
        var valid3 = MeldValidator.validateGroup(List.of(
                Tile.normal(1, TileColor.RED, 8),
                Tile.normal(2, TileColor.BLUE, 8),
                Tile.normal(3, TileColor.BLACK, 8)
        ), OKEY_COLOR, OKEY_NUM);
        assertTrue(valid3.valid());
        assertEquals(MeldType.GROUP, valid3.type());
        assertEquals(24, valid3.pointValue());

        var dupColor = MeldValidator.validateGroup(List.of(
                Tile.normal(1, TileColor.RED, 8),
                Tile.normal(2, TileColor.RED, 8),
                Tile.normal(3, TileColor.BLACK, 8)
        ), OKEY_COLOR, OKEY_NUM);
        assertFalse(dupColor.valid());
    }

    @Test
    void validatesPairsWithAndWithoutOkey() {
        var normalPair = MeldValidator.validatePair(List.of(
                Tile.normal(1, TileColor.YELLOW, 11),
                Tile.normal(2, TileColor.YELLOW, 11)
        ), OKEY_COLOR, OKEY_NUM);
        assertTrue(normalPair.valid());
        assertEquals(22, normalPair.pointValue());

        var okeyPair = MeldValidator.validatePair(List.of(
                Tile.normal(1, TileColor.RED, 13),
                Tile.normal(99, TileColor.BLUE, 7) // Okey
        ), OKEY_COLOR, OKEY_NUM);
        assertTrue(okeyPair.valid());
        assertEquals(26, okeyPair.pointValue());
    }

    @Test
    void validatesLayOffAndOkeySwap() {
        Tile okey = Tile.normal(50, TileColor.BLUE, 7);
        Meld runWithOkey = new Meld("M1", MeldType.RUN, List.of(
                Tile.normal(1, TileColor.RED, 8),
                okey, // acts as RED 9
                Tile.normal(2, TileColor.RED, 10)
        ), 0, 27);

        // Lay off RED 11
        var layOff = MeldValidator.validateLayOff(runWithOkey, Tile.normal(3, TileColor.RED, 11), OKEY_COLOR, OKEY_NUM);
        assertTrue(layOff.valid());
        assertEquals(38, layOff.pointValue());

        // Swap RED 9 to reclaim Okey
        Optional<MeldValidator.OkeySwapResult> swap = MeldValidator.trySwapOkey(
                runWithOkey, Tile.normal(4, TileColor.RED, 9), OKEY_COLOR, OKEY_NUM);
        assertTrue(swap.isPresent());
        assertEquals(okey, swap.get().reclaimedOkey());
        assertEquals(27, swap.get().updatedMeld().pointValue());
    }
}
