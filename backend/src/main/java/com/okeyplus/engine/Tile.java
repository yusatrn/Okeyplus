package com.okeyplus.engine;

import java.util.Objects;

/**
 * Represents a single physical tile in a 106-tile 101 Okey set.
 * Each tile has a unique id (1..106) so server-side validation can prevent duplication or spoofing.
 */
public class Tile {
    private int id;
    private TileColor color; // null for fake joker before resolution
    private int number;      // 1..13, or 0 for fake joker
    private boolean fakeJoker;

    public Tile() {
    }

    public Tile(int id, TileColor color, int number, boolean fakeJoker) {
        this.id = id;
        this.color = color;
        this.number = number;
        this.fakeJoker = fakeJoker;
    }

    public static Tile normal(int id, TileColor color, int number) {
        return new Tile(id, color, number, false);
    }

    public static Tile fakeJoker(int id) {
        return new Tile(id, null, 0, true);
    }

    /**
     * Returns true if this tile acts as the wildcard Okey in the current round.
     * Note: Fake jokers are NEVER wildcards; they assume the face value of the Okey tile.
     */
    public boolean isOkey(TileColor okeyColor, int okeyNumber) {
        return !fakeJoker && this.color == okeyColor && this.number == okeyNumber;
    }

    /**
     * Effective color when placed in a meld (fake joker takes okeyColor).
     */
    public TileColor effectiveColor(TileColor okeyColor) {
        return fakeJoker ? okeyColor : this.color;
    }

    /**
     * Effective number when placed in a meld (fake joker takes okeyNumber).
     */
    public int effectiveNumber(int okeyNumber) {
        return fakeJoker ? okeyNumber : this.number;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public TileColor getColor() {
        return color;
    }

    public void setColor(TileColor color) {
        this.color = color;
    }

    public int getNumber() {
        return number;
    }

    public void setNumber(int number) {
        this.number = number;
    }

    public boolean isFakeJoker() {
        return fakeJoker;
    }

    public void setFakeJoker(boolean fakeJoker) {
        this.fakeJoker = fakeJoker;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Tile tile)) return false;
        return id == tile.id;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        if (fakeJoker) return "FAKE_JOKER(#" + id + ")";
        return color + "-" + number + "(#" + id + ")";
    }
}
