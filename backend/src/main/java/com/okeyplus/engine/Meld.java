package com.okeyplus.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents a validated meld (Run, Group, or Pair) placed on the table.
 */
public class Meld {
    private String id;
    private MeldType type;
    private List<Tile> tiles = new ArrayList<>();
    private int ownerSeat;
    private int pointValue;

    public Meld() {
    }

    public Meld(String id, MeldType type, List<Tile> tiles, int ownerSeat, int pointValue) {
        this.id = id;
        this.type = type;
        this.tiles = new ArrayList<>(tiles);
        this.ownerSeat = ownerSeat;
        this.pointValue = pointValue;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public MeldType getType() {
        return type;
    }

    public void setType(MeldType type) {
        this.type = type;
    }

    public List<Tile> getTiles() {
        return tiles;
    }

    public void setTiles(List<Tile> tiles) {
        this.tiles = new ArrayList<>(tiles);
    }

    public int getOwnerSeat() {
        return ownerSeat;
    }

    public void setOwnerSeat(int ownerSeat) {
        this.ownerSeat = ownerSeat;
    }

    public int getPointValue() {
        return pointValue;
    }

    public void setPointValue(int pointValue) {
        this.pointValue = pointValue;
    }
}
