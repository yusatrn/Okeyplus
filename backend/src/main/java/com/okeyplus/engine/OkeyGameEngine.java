package com.okeyplus.engine;

import java.util.*;

/**
 * Pure, server-authoritative 101 Okey game engine.
 * Enforces every rule of classic Turkish 101 Okey and prevents illegal or spoofed moves.
 */
public class OkeyGameEngine {

    public static final int MIN_OPEN_POINTS = 101;
    public static final int MIN_OPEN_PAIRS = 5;
    public static final int DEFAULT_TURN_TIMEOUT_MS = 45_000;

    private final long turnTimeoutMs;

    public OkeyGameEngine() {
        this(DEFAULT_TURN_TIMEOUT_MS);
    }

    public OkeyGameEngine(long turnTimeoutMs) {
        this.turnTimeoutMs = turnTimeoutMs;
    }

    /**
     * Generates the exact 106-tile 101 Okey set:
     * 4 colors x 13 numbers x 2 copies = 104 normal tiles + 2 fake jokers = 106 tiles.
     */
    public static List<Tile> createFullDeck() {
        List<Tile> tiles = new ArrayList<>(106);
        int id = 1;
        for (int copy = 0; copy < 2; copy++) {
            for (TileColor color : TileColor.values()) {
                for (int num = 1; num <= 13; num++) {
                    tiles.add(Tile.normal(id++, color, num));
                }
            }
        }
        tiles.add(Tile.fakeJoker(id++));
        tiles.add(Tile.fakeJoker(id));
        return tiles;
    }

    /**
     * Starts a new round: shuffles 106 tiles, selects indicator & Okey, deals 22 tiles to starter
     * and 21 tiles to the other 3 players.
     */
    public void startRound(GameState state, Random rng) {
        if (state.getPlayers().size() != 4) {
            throw new IllegalStateException("101 Okey requires exactly 4 players.");
        }

        state.setRoundNumber(state.getRoundNumber() + 1);
        state.setTurnNumber(1);
        state.getTableMelds().clear();
        state.setTakenDiscardTile(null);
        state.setTakenDiscardFromSeat(-1);
        state.setMustOpenBecauseTookDiscard(false);
        state.setLastRoundSummary(null);

        for (PlayerState p : state.getPlayers()) {
            p.resetForNewRound();
        }

        List<Tile> deck = createFullDeck();
        Collections.shuffle(deck, rng);

        // Select indicator tile (must be a normal tile, not a fake joker)
        Tile indicator = null;
        for (int i = 0; i < deck.size(); i++) {
            if (!deck.get(i).isFakeJoker()) {
                indicator = deck.remove(i);
                break;
            }
        }
        Objects.requireNonNull(indicator, "Indicator tile must exist");

        state.setIndicatorTile(indicator);
        state.setOkeyColor(indicator.getColor());
        state.setOkeyNumber((indicator.getNumber() % 13) + 1);

        int starterSeat = (state.getRoundNumber() == 1)
                ? rng.nextInt(4)
                : state.getNextSeat(state.getDealerSeat());
        state.setDealerSeat(starterSeat);
        state.setCurrentSeat(starterSeat);

        // Deal 22 tiles to starter, 21 tiles to other 3 players
        for (int s = 0; s < 4; s++) {
            int count = (s == starterSeat) ? 22 : 21;
            List<Tile> hand = state.getPlayer(s).getHand();
            for (int i = 0; i < count; i++) {
                hand.add(deck.remove(deck.size() - 1));
            }
        }

        state.setDeck(deck);
        state.setPhase(TurnPhase.PLAY_OR_DISCARD);
        state.setTurnDeadlineMs(System.currentTimeMillis() + turnTimeoutMs);

        state.addLog(String.format("El %d başladı! Gösterge: %s %d, Okey: %s %d. İlk sıra %s oyuncusunda.",
                state.getRoundNumber(),
                colorTr(indicator.getColor()), indicator.getNumber(),
                colorTr(state.getOkeyColor()), state.getOkeyNumber(),
                state.getPlayer(starterSeat).getUsername()));
    }

    /**
     * Draws the top tile from the center closed deck.
     */
    public Tile drawFromDeck(GameState state, int seat) {
        assertTurnAndPhase(state, seat, TurnPhase.DRAW);

        if (state.getDeck().isEmpty()) {
            finishRound(state, -1, FinishType.DECK_EMPTY);
            return null;
        }

        Tile drawn = state.getDeck().remove(state.getDeck().size() - 1);
        PlayerState player = state.getPlayer(seat);
        player.getHand().add(drawn);
        state.setPhase(TurnPhase.PLAY_OR_DISCARD);
        state.setTakenDiscardTile(null);
        state.setTakenDiscardFromSeat(-1);
        state.setMustOpenBecauseTookDiscard(false);
        state.addLog(player.getUsername() + " ortadan taş çekti.");
        return drawn;
    }

    /**
     * Takes the last discarded tile from the previous player (counter-clockwise neighbor).
     * In classic 101 Okey, if the player has not opened yet, taking the discard requires opening this turn
     * (or returning the discard before opening).
     */
    public Tile drawFromDiscard(GameState state, int seat) {
        assertTurnAndPhase(state, seat, TurnPhase.DRAW);

        int prevSeat = state.getPreviousSeat(seat);
        PlayerState prevPlayer = state.getPlayer(prevSeat);
        if (prevPlayer.getDiscardPile().isEmpty()) {
            throw new IllegalStateException("Önceki oyuncunun attığı taş bulunmuyor.");
        }

        Tile taken = prevPlayer.getDiscardPile().remove(prevPlayer.getDiscardPile().size() - 1);
        PlayerState player = state.getPlayer(seat);
        player.getHand().add(taken);

        state.setPhase(TurnPhase.PLAY_OR_DISCARD);
        state.setTakenDiscardTile(taken);
        state.setTakenDiscardFromSeat(prevSeat);
        state.setMustOpenBecauseTookDiscard(!player.isOpened());

        state.addLog(player.getUsername() + ", " + prevPlayer.getUsername() + " oyuncusunun attığı taşı aldı.");
        return taken;
    }

    /**
     * Returns a previously taken discard back to the previous player's discard pile if the player
     * changed their mind before opening.
     */
    public void returnTakenDiscard(GameState state, int seat) {
        assertTurnAndPhase(state, seat, TurnPhase.PLAY_OR_DISCARD);
        if (state.getTakenDiscardTile() == null || state.getTakenDiscardFromSeat() < 0) {
            throw new IllegalStateException("Geri bırakılacak yan taş yok.");
        }
        PlayerState player = state.getPlayer(seat);
        Tile taken = state.getTakenDiscardTile();
        if (!player.getHand().remove(taken)) {
            throw new IllegalStateException("Alınan yan taş artık elinizde değil.");
        }

        state.getPlayer(state.getTakenDiscardFromSeat()).getDiscardPile().add(taken);
        state.setTakenDiscardTile(null);
        state.setTakenDiscardFromSeat(-1);
        state.setMustOpenBecauseTookDiscard(false);
        state.setPhase(TurnPhase.DRAW);
        state.addLog(player.getUsername() + " aldığı yan taşı geri koydu.");
    }

    /**
     * Opens the player's hand with Runs/Groups (requires total >= 101 on first open)
     * or adds additional Runs/Groups to the table if already opened.
     */
    public List<Meld> openMelds(GameState state, int seat, List<List<Integer>> meldTileIdGroups) {
        assertTurnAndPhase(state, seat, TurnPhase.PLAY_OR_DISCARD);
        if (meldTileIdGroups == null || meldTileIdGroups.isEmpty()) {
            throw new IllegalArgumentException("Açmak için en az bir per seçmelisiniz.");
        }

        PlayerState player = state.getPlayer(seat);
        Map<Integer, Tile> handMap = indexHand(player);
        Set<Integer> usedIds = new HashSet<>();

        List<MeldValidator.ValidationResult> validated = new ArrayList<>();
        int totalPoints = 0;

        for (List<Integer> groupIds : meldTileIdGroups) {
            List<Tile> groupTiles = new ArrayList<>();
            for (Integer id : groupIds) {
                if (!usedIds.add(id)) {
                    throw new IllegalArgumentException("Aynı taş birden fazla perde kullanılamaz.");
                }
                Tile t = handMap.get(id);
                if (t == null) {
                    throw new IllegalArgumentException("Seçilen taş elinizde bulunmuyor.");
                }
                groupTiles.add(t);
            }
            MeldValidator.ValidationResult res = MeldValidator.validateRunOrGroup(
                    groupTiles, state.getOkeyColor(), state.getOkeyNumber());
            if (!res.valid()) {
                throw new IllegalArgumentException(res.error());
            }
            validated.add(res);
            totalPoints += res.pointValue();
        }

        boolean firstOpen = !player.isOpened();
        if (firstOpen && totalPoints < MIN_OPEN_POINTS) {
            throw new IllegalArgumentException(
                    "El açmak için perlerin toplamı en az 101 olmalıdır (Şu anki toplam: " + totalPoints + ").");
        }

        // Apply state transition
        List<Meld> createdMelds = new ArrayList<>();
        for (MeldValidator.ValidationResult res : validated) {
            String meldId = "M-" + state.getRoundNumber() + "-" + (state.getTableMelds().size() + 1) + "-" + UUID.randomUUID().toString().substring(0, 4);
            Meld m = new Meld(meldId, res.type(), res.orderedTiles(), seat, res.pointValue());
            state.getTableMelds().add(m);
            createdMelds.add(m);
            for (Tile t : res.orderedTiles()) {
                player.getHand().remove(t);
            }
        }

        if (firstOpen) {
            player.setOpened(true);
            player.setOpenedByPairs(false);
            player.setOpenedTurnNumber(state.getTurnNumber());
            player.setOpenPoints(totalPoints);
            state.setMustOpenBecauseTookDiscard(false);
            state.addLog(player.getUsername() + " " + totalPoints + " puanla el açtı!");
        } else {
            player.setOpenPoints(player.getOpenPoints() + totalPoints);
            state.addLog(player.getUsername() + " masaya " + createdMelds.size() + " yeni per indirdi (+" + totalPoints + " puan).");
        }

        // Check immediate finish if hand became completely empty
        if (player.getHand().isEmpty()) {
            FinishType finishType = (player.getOpenedTurnNumber() == state.getTurnNumber())
                    ? FinishType.ELDEN_FINISH
                    : FinishType.NORMAL;
            finishRound(state, seat, finishType);
        }

        return createdMelds;
    }

    /**
     * Opens the player's hand by Pairs (Çift Açma - requires at least 5 valid pairs on first open)
     * or places additional pairs if already opened by pairs.
     */
    public List<Meld> openPairs(GameState state, int seat, List<List<Integer>> pairTileIdGroups) {
        assertTurnAndPhase(state, seat, TurnPhase.PLAY_OR_DISCARD);
        if (pairTileIdGroups == null || pairTileIdGroups.isEmpty()) {
            throw new IllegalArgumentException("Çift açmak için çiftlerinizi seçmelisiniz.");
        }

        PlayerState player = state.getPlayer(seat);
        boolean firstOpen = !player.isOpened();
        if (firstOpen && pairTileIdGroups.size() < MIN_OPEN_PAIRS) {
            throw new IllegalArgumentException(
                    "Çift açmak için en az 5 çift gereklidir (Seçilen: " + pairTileIdGroups.size() + ").");
        }

        Map<Integer, Tile> handMap = indexHand(player);
        Set<Integer> usedIds = new HashSet<>();
        List<MeldValidator.ValidationResult> validated = new ArrayList<>();

        for (List<Integer> pairIds : pairTileIdGroups) {
            List<Tile> pairTiles = new ArrayList<>();
            for (Integer id : pairIds) {
                if (!usedIds.add(id)) {
                    throw new IllegalArgumentException("Aynı taş birden fazla çiftte kullanılamaz.");
                }
                Tile t = handMap.get(id);
                if (t == null) {
                    throw new IllegalArgumentException("Seçilen taş elinizde bulunmuyor.");
                }
                pairTiles.add(t);
            }
            MeldValidator.ValidationResult res = MeldValidator.validatePair(
                    pairTiles, state.getOkeyColor(), state.getOkeyNumber());
            if (!res.valid()) {
                throw new IllegalArgumentException(res.error());
            }
            validated.add(res);
        }

        List<Meld> created = new ArrayList<>();
        for (MeldValidator.ValidationResult res : validated) {
            String meldId = "P-" + state.getRoundNumber() + "-" + (state.getTableMelds().size() + 1) + "-" + UUID.randomUUID().toString().substring(0, 4);
            Meld m = new Meld(meldId, MeldType.PAIR, res.orderedTiles(), seat, res.pointValue());
            state.getTableMelds().add(m);
            created.add(m);
            for (Tile t : res.orderedTiles()) {
                player.getHand().remove(t);
            }
        }

        if (firstOpen) {
            player.setOpened(true);
            player.setOpenedByPairs(true);
            player.setOpenedTurnNumber(state.getTurnNumber());
            state.setMustOpenBecauseTookDiscard(false);
            state.addLog(player.getUsername() + " " + validated.size() + " çiftle el açtı!");
        } else {
            state.addLog(player.getUsername() + " masaya " + validated.size() + " yeni çift indirdi.");
        }

        if (player.getHand().isEmpty()) {
            finishRound(state, seat, FinishType.PAIR_FINISH);
        }

        return created;
    }

    /**
     * Lays off a single tile from an opened player's hand onto an existing RUN or GROUP meld on the table.
     */
    public Meld layOffTile(GameState state, int seat, int tileId, String targetMeldId) {
        assertTurnAndPhase(state, seat, TurnPhase.PLAY_OR_DISCARD);
        PlayerState player = state.getPlayer(seat);
        if (!player.isOpened()) {
            throw new IllegalStateException("Taş işlemek için önce elinizi açmalısınız.");
        }

        Tile tile = findTileInHand(player, tileId);
        Meld target = findMeld(state, targetMeldId);

        MeldValidator.ValidationResult res = MeldValidator.validateLayOff(
                target, tile, state.getOkeyColor(), state.getOkeyNumber());
        if (!res.valid()) {
            throw new IllegalArgumentException(res.error());
        }

        player.getHand().remove(tile);
        target.setTiles(res.orderedTiles());
        target.setPointValue(res.pointValue());

        state.addLog(player.getUsername() + " masadaki pere taş işledi.");

        if (player.getHand().isEmpty()) {
            FinishType finishType = player.isOpenedByPairs()
                    ? FinishType.PAIR_FINISH
                    : (player.getOpenedTurnNumber() == state.getTurnNumber()
                    ? FinishType.ELDEN_FINISH
                    : FinishType.NORMAL);
            finishRound(state, seat, finishType);
        }

        return target;
    }

    /**
     * Swaps a real tile from an opened player's hand with an Okey sitting inside a table meld,
     * returning the reclaimed Okey to the player's hand.
     */
    public Tile swapOkeyInMeld(GameState state, int seat, int tileId, String targetMeldId) {
        assertTurnAndPhase(state, seat, TurnPhase.PLAY_OR_DISCARD);
        PlayerState player = state.getPlayer(seat);
        if (!player.isOpened()) {
            throw new IllegalStateException("Okey almak için önce elinizi açmalısınız.");
        }

        Tile replacement = findTileInHand(player, tileId);
        Meld target = findMeld(state, targetMeldId);

        MeldValidator.OkeySwapResult swap = MeldValidator.trySwapOkey(
                target, replacement, state.getOkeyColor(), state.getOkeyNumber())
                .orElseThrow(() -> new IllegalArgumentException("Bu taş bu perdeki okey ile değiştirilemez."));

        player.getHand().remove(replacement);
        target.setTiles(swap.updatedMeld().orderedTiles());
        target.setPointValue(swap.updatedMeld().pointValue());
        player.getHand().add(swap.reclaimedOkey());

        state.addLog(player.getUsername() + " masadaki perden Okey taşı aldı!");
        return swap.reclaimedOkey();
    }

    /**
     * Discards a tile to end the player's turn. If this empties the player's hand, the round ends immediately.
     */
    public Tile discardTile(GameState state, int seat, int tileId) {
        assertTurnAndPhase(state, seat, TurnPhase.PLAY_OR_DISCARD);
        PlayerState player = state.getPlayer(seat);

        if (state.isMustOpenBecauseTookDiscard()) {
            throw new IllegalStateException("Yan taş aldığınız için elinizi açmalı veya yan taşı geri koymalısınız.");
        }

        Tile tile = findTileInHand(player, tileId);
        player.getHand().remove(tile);
        player.getDiscardPile().add(tile);

        // Did the player finish their hand?
        if (player.getHand().isEmpty()) {
            boolean discardedOkey = tile.isOkey(state.getOkeyColor(), state.getOkeyNumber());
            boolean elden = player.isOpened() && player.getOpenedTurnNumber() == state.getTurnNumber();
            FinishType finishType;
            if (elden && discardedOkey) {
                finishType = FinishType.ELDEN_OKEY_FINISH;
            } else if (discardedOkey) {
                finishType = FinishType.OKEY_DISCARD;
            } else if (player.isOpenedByPairs()) {
                finishType = FinishType.PAIR_FINISH;
            } else if (elden) {
                finishType = FinishType.ELDEN_FINISH;
            } else {
                finishType = FinishType.NORMAL;
            }
            finishRound(state, seat, finishType);
            return tile;
        }

        // Advance turn clockwise
        state.setTakenDiscardTile(null);
        state.setTakenDiscardFromSeat(-1);
        state.setMustOpenBecauseTookDiscard(false);
        state.setCurrentSeat(state.getNextSeat(seat));
        state.setTurnNumber(state.getTurnNumber() + 1);
        state.setPhase(TurnPhase.DRAW);
        state.setTurnDeadlineMs(System.currentTimeMillis() + turnTimeoutMs);

        state.addLog(player.getUsername() + " taş attı. Sıra: " + state.getCurrentPlayer().getUsername());
        return tile;
    }

    /**
     * Automatic fallback move when a player's turn timer expires.
     */
    public void executeTimeoutMove(GameState state) {
        if (state.getPhase() == TurnPhase.ROUND_OVER || state.getPhase() == TurnPhase.GAME_OVER
                || state.getPhase() == TurnPhase.WAITING_FOR_PLAYERS) {
            return;
        }
        int seat = state.getCurrentSeat();
        PlayerState player = state.getPlayer(seat);

        if (state.getPhase() == TurnPhase.DRAW) {
            drawFromDeck(state, seat);
            if (state.getPhase() != TurnPhase.PLAY_OR_DISCARD) {
                return; // deck empty ended the round
            }
        }

        if (state.isMustOpenBecauseTookDiscard()) {
            returnTakenDiscard(state, seat);
            drawFromDeck(state, seat);
            if (state.getPhase() != TurnPhase.PLAY_OR_DISCARD) {
                return;
            }
        }

        // Discard highest value non-okey tile (or last tile if only okeys remain)
        Tile toDiscard = player.getHand().stream()
                .filter(t -> !t.isOkey(state.getOkeyColor(), state.getOkeyNumber()))
                .max(Comparator.comparingInt(t -> t.effectiveNumber(state.getOkeyNumber())))
                .orElse(player.getHand().get(0));

        state.addLog(player.getUsername() + " süresi dolduğu için otomatik taş attı.");
        discardTile(state, seat, toDiscard.getId());
    }

    private void finishRound(GameState state, int winnerSeat, FinishType finishType) {
        RoundSummary summary = ScoringEngine.scoreRound(state, winnerSeat, finishType);
        state.setLastRoundSummary(summary);
        state.getRoundHistory().add(summary);

        if (state.getRoundNumber() >= state.getMaxRounds()) {
            state.setPhase(TurnPhase.GAME_OVER);
            state.addLog("Oyun sona erdi! Kazanan: " + summary.winnerUsername());
        } else {
            state.setPhase(TurnPhase.ROUND_OVER);
            state.addLog("El " + state.getRoundNumber() + " bitti! Kazanan: " + summary.winnerUsername());
        }
    }

    private void assertTurnAndPhase(GameState state, int seat, TurnPhase expectedPhase) {
        if (state.getPhase() != expectedPhase) {
            throw new IllegalStateException("Bu hamle şu anki oyun aşamasında yapılamaz (" + state.getPhase() + ").");
        }
        if (state.getCurrentSeat() != seat) {
            throw new IllegalStateException("Sıra sizde değil.");
        }
    }

    private Map<Integer, Tile> indexHand(PlayerState player) {
        Map<Integer, Tile> map = new HashMap<>();
        for (Tile t : player.getHand()) {
            map.put(t.getId(), t);
        }
        return map;
    }

    private Tile findTileInHand(PlayerState player, int tileId) {
        return player.getHand().stream()
                .filter(t -> t.getId() == tileId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Seçilen taş elinizde bulunmuyor."));
    }

    private Meld findMeld(GameState state, String meldId) {
        return state.getTableMelds().stream()
                .filter(m -> m.getId().equals(meldId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Hedef per masada bulunamadı."));
    }

    public static String colorTr(TileColor c) {
        if (c == null) return "Sahte";
        return switch (c) {
            case RED -> "Kırmızı";
            case BLACK -> "Siyah";
            case BLUE -> "Mavi";
            case YELLOW -> "Sarı";
        };
    }
}
