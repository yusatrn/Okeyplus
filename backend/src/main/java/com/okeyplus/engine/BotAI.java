package com.okeyplus.engine;

import java.util.*;

/**
 * Strategic 101 Okey Bot AI supporting EASY, MEDIUM, and HARD difficulty levels.
 * Performs real meld search (runs, groups, pairs, Okey substitution), 101 point calculation,
 * opening decisions, table lay-offs, Okey swaps, and opponent-aware discarding.
 */
public class BotAI {

    private final OkeyGameEngine engine;
    private final Random rng;

    public BotAI(OkeyGameEngine engine) {
        this(engine, new Random());
    }

    public BotAI(OkeyGameEngine engine, Random rng) {
        this.engine = engine;
        this.rng = rng;
    }

    /**
     * Executes a complete turn for the current bot player (draw -> open/lay-off -> discard).
     */
    public void playTurn(GameState state) {
        if (state.getPhase() == TurnPhase.ROUND_OVER || state.getPhase() == TurnPhase.GAME_OVER
                || state.getPhase() == TurnPhase.WAITING_FOR_PLAYERS) {
            return;
        }

        int seat = state.getCurrentSeat();
        PlayerState bot = state.getPlayer(seat);
        BotDifficulty diff = bot.getBotDifficulty() != null ? bot.getBotDifficulty() : BotDifficulty.MEDIUM;

        // 1. DRAW PHASE
        if (state.getPhase() == TurnPhase.DRAW) {
            decideAndDraw(state, seat, bot, diff);
            if (state.getPhase() != TurnPhase.PLAY_OR_DISCARD) {
                return; // Deck empty ended the round
            }
        }

        // 2. PLAY PHASE (Open, Place Additional Melds, Swap Okey, Lay Off)
        if (state.getPhase() == TurnPhase.PLAY_OR_DISCARD) {
            decideAndPlayMelds(state, seat, bot, diff);
            if (state.getPhase() != TurnPhase.PLAY_OR_DISCARD) {
                return; // Bot emptied its hand and won!
            }
        }

        // 3. DISCARD PHASE
        if (state.getPhase() == TurnPhase.PLAY_OR_DISCARD) {
            // Safety check: if somehow mustOpenBecauseTookDiscard is still true, return it and draw from deck
            if (state.isMustOpenBecauseTookDiscard()) {
                engine.returnTakenDiscard(state, seat);
                engine.drawFromDeck(state, seat);
                if (state.getPhase() != TurnPhase.PLAY_OR_DISCARD) {
                    return;
                }
            }
            Tile discard = chooseDiscard(state, seat, bot, diff);
            engine.discardTile(state, seat, discard.getId());
        }
    }

    private void decideAndDraw(GameState state, int seat, PlayerState bot, BotDifficulty diff) {
        int prevSeat = state.getPreviousSeat(seat);
        Tile prevDiscard = state.getPlayer(prevSeat).peekLastDiscard();

        if (prevDiscard != null
                && !prevDiscard.isOkey(state.getOkeyColor(), state.getOkeyNumber())
                && diff != BotDifficulty.EASY) {
            boolean shouldTake = false;
            if (bot.isOpened()) {
                for (Meld m : state.getTableMelds()) {
                    if (MeldValidator.validateLayOff(m, prevDiscard, state.getOkeyColor(), state.getOkeyNumber()).valid()) {
                        shouldTake = true;
                        break;
                    }
                }
            } else {
                // Not opened yet: only take if prevDiscard is ACTUALLY USED in an opening >= minOpenPoints (or >= minOpenPairs)
                List<Tile> simulated = new ArrayList<>(bot.getHand());
                simulated.add(prevDiscard);
                MeldPlan plan = findBestMeldPlan(simulated, state.getOkeyColor(), state.getOkeyNumber(), diff == BotDifficulty.HARD);
                boolean usesTakenInMelds = plan.melds().stream().flatMap(List::stream)
                        .anyMatch(t -> t.getId() == prevDiscard.getId());
                if (plan.totalPoints() >= state.getMinOpenPoints() && usesTakenInMelds) {
                    shouldTake = true;
                } else {
                    List<List<Tile>> pairs = findBestPairs(simulated, state.getOkeyColor(), state.getOkeyNumber());
                    boolean usesTakenInPairs = pairs.stream().flatMap(List::stream)
                            .anyMatch(t -> t.getId() == prevDiscard.getId());
                    if (pairs.size() >= state.getMinOpenPairs() && usesTakenInPairs) {
                        shouldTake = true;
                    }
                }
            }

            if (shouldTake) {
                engine.drawFromDiscard(state, seat);
                return;
            }
        }

        engine.drawFromDeck(state, seat);
    }

    private void decideAndPlayMelds(GameState state, int seat, PlayerState bot, BotDifficulty diff) {
        TileColor okeyColor = state.getOkeyColor();
        int okeyNumber = state.getOkeyNumber();

        if (!bot.isOpened()) {
            int requiredPoints = state.getMinOpenPoints();
            int requiredPairs = Math.max(state.getMinOpenPairs(), diff == BotDifficulty.EASY ? 6 : OkeyGameEngine.MIN_OPEN_PAIRS);
            Tile mustUse = state.isMustOpenBecauseTookDiscard() ? state.getTakenDiscardTile() : null;

            MeldPlan plan = null;
            if (diff == BotDifficulty.HARD) {
                List<Tile> withoutOkeys = bot.getHand().stream()
                        .filter(t -> !t.isOkey(okeyColor, okeyNumber))
                        .toList();
                MeldPlan noOkeyPlan = findBestMeldPlan(withoutOkeys, okeyColor, okeyNumber, true);
                boolean okMustUse = mustUse == null || noOkeyPlan.melds().stream().flatMap(List::stream)
                        .anyMatch(t -> t.getId() == mustUse.getId());
                if (noOkeyPlan.totalPoints() >= requiredPoints && okMustUse) {
                    plan = noOkeyPlan;
                }
            }
            if (plan == null) {
                plan = findBestMeldPlan(bot.getHand(), okeyColor, okeyNumber, diff != BotDifficulty.EASY);
            }

            boolean planUsesMust = mustUse == null || plan.melds().stream().flatMap(List::stream)
                    .anyMatch(t -> t.getId() == mustUse.getId());

            if (plan.totalPoints() >= requiredPoints && planUsesMust) {
                List<List<Integer>> groups = toIdGroups(plan.melds());
                engine.openMelds(state, seat, groups);
                if (state.getPhase() != TurnPhase.PLAY_OR_DISCARD) return;
            } else {
                List<List<Tile>> pairs = findBestPairs(bot.getHand(), okeyColor, okeyNumber);
                boolean pairsUseMust = mustUse == null || pairs.stream().flatMap(List::stream)
                        .anyMatch(t -> t.getId() == mustUse.getId());
                if (pairs.size() >= requiredPairs && pairsUseMust) {
                    engine.openPairs(state, seat, toIdGroups(pairs));
                    if (state.getPhase() != TurnPhase.PLAY_OR_DISCARD) return;
                }
            }
        }

        // If opened now (or previously), try Okey swaps, additional melds, and lay-offs
        if (bot.isOpened()) {
            // Hard bot checks for Okey swaps on table melds
            if (diff == BotDifficulty.HARD) {
                boolean swapped;
                do {
                    swapped = false;
                    for (Tile t : new ArrayList<>(bot.getHand())) {
                        for (Meld m : state.getTableMelds()) {
                            if (MeldValidator.trySwapOkey(m, t, okeyColor, okeyNumber).isPresent()) {
                                engine.swapOkeyInMeld(state, seat, t.getId(), m.getId());
                                swapped = true;
                                break;
                            }
                        }
                        if (swapped) break;
                    }
                } while (swapped && state.getPhase() == TurnPhase.PLAY_OR_DISCARD);
            }

            // Place any new complete melds from remaining hand
            if (!bot.isOpenedByPairs()) {
                MeldPlan extraPlan = findBestMeldPlan(bot.getHand(), okeyColor, okeyNumber, diff != BotDifficulty.EASY);
                if (!extraPlan.melds().isEmpty()) {
                    // If placing all melds leaves 0 tiles, that's a win! If it leaves >= 1, we'll discard 1.
                    engine.openMelds(state, seat, toIdGroups(extraPlan.melds()));
                    if (state.getPhase() != TurnPhase.PLAY_OR_DISCARD) return;
                }
            } else {
                List<List<Tile>> extraPairs = findBestPairs(bot.getHand(), okeyColor, okeyNumber);
                if (!extraPairs.isEmpty()) {
                    engine.openPairs(state, seat, toIdGroups(extraPairs));
                    if (state.getPhase() != TurnPhase.PLAY_OR_DISCARD) return;
                }
            }

            // Lay off individual tiles onto table melds
            boolean laidOff;
            do {
                laidOff = false;
                for (Tile t : new ArrayList<>(bot.getHand())) {
                    // If only 1 tile left and it's an Okey, keep it to discard as Okey finish (-202)!
                    if (bot.getHand().size() == 1 && t.isOkey(okeyColor, okeyNumber)) {
                        break;
                    }
                    // Easy bots occasionally skip lay-offs if it's an Okey
                    if (t.isOkey(okeyColor, okeyNumber) && bot.getHand().size() > 2) {
                        continue;
                    }
                    for (Meld m : state.getTableMelds()) {
                        if (MeldValidator.validateLayOff(m, t, okeyColor, okeyNumber).valid()) {
                            engine.layOffTile(state, seat, t.getId(), m.getId());
                            laidOff = true;
                            break;
                        }
                    }
                    if (laidOff || state.getPhase() != TurnPhase.PLAY_OR_DISCARD) break;
                }
            } while (laidOff && state.getPhase() == TurnPhase.PLAY_OR_DISCARD);
        }
    }

    private Tile chooseDiscard(GameState state, int seat, PlayerState bot, BotDifficulty diff) {
        List<Tile> hand = bot.getHand();
        if (hand.size() == 1) {
            return hand.get(0); // Finishing tile (even if Okey -> Okey Finish!)
        }

        TileColor okeyColor = state.getOkeyColor();
        int okeyNumber = state.getOkeyNumber();

        List<Tile> candidates = hand.stream()
                .filter(t -> !t.isOkey(okeyColor, okeyNumber))
                .toList();
        if (candidates.isEmpty()) {
            return hand.get(0);
        }

        if (diff == BotDifficulty.EASY) {
            // Easy: pick randomly among non-meld, non-işlek tiles
            MeldPlan currentMelds = findBestMeldPlan(hand, okeyColor, okeyNumber, false);
            Set<Integer> meldIds = new HashSet<>();
            for (List<Tile> m : currentMelds.melds()) {
                for (Tile t : m) meldIds.add(t.getId());
            }
            List<Tile> safe = candidates.stream()
                    .filter(t -> !OkeyGameEngine.isPlayableOnTable(state, t))
                    .toList();
            List<Tile> basePool = safe.isEmpty() ? candidates : safe;
            List<Tile> loose = basePool.stream().filter(t -> !meldIds.contains(t.getId())).toList();
            List<Tile> pool = loose.isEmpty() ? basePool : loose;
            return pool.get(rng.nextInt(pool.size()));
        }

        // MEDIUM & HARD: evaluate keep-value of each tile; discard the lowest keep-value tile
        MeldPlan currentMelds = findBestMeldPlan(hand, okeyColor, okeyNumber, true);
        Set<Integer> meldIds = new HashSet<>();
        for (List<Tile> m : currentMelds.melds()) {
            for (Tile t : m) meldIds.add(t.getId());
        }

        Tile bestDiscard = candidates.get(0);
        double lowestKeepScore = Double.MAX_VALUE;

        for (Tile t : candidates) {
            double keepScore = 0;

            if (meldIds.contains(t.getId())) {
                keepScore += 100; // Part of an active meld
            }

            // Synergy with other tiles in hand (adjacent numbers same color, or same number diff color)
            TileColor c = t.effectiveColor(okeyColor);
            int n = t.effectiveNumber(okeyNumber);
            for (Tile other : hand) {
                if (other.getId() == t.getId() || other.isOkey(okeyColor, okeyNumber)) continue;
                TileColor oc = other.effectiveColor(okeyColor);
                int on = other.effectiveNumber(okeyNumber);
                if (oc == c && Math.abs(on - n) == 1) keepScore += 18;
                if (oc == c && Math.abs(on - n) == 2) keepScore += 7;
                if (oc != c && on == n) keepScore += 16;
                if (oc == c && on == n) keepScore += 6; // pair potential
            }

            // Once opened, prefer shedding higher-value deadwood to reduce potential penalty
            if (bot.isOpened()) {
                keepScore -= n * 1.5;
            } else {
                // Before opening, higher tiles help reach 101 faster
                keepScore += n * 0.6;
            }

            // Avoid discarding işlek tiles (+101 penalty in official 101 Okey!)
            if (OkeyGameEngine.isPlayableOnTable(state, t)) {
                keepScore += 500;
            }

            if (keepScore < lowestKeepScore) {
                lowestKeepScore = keepScore;
                bestDiscard = t;
            }
        }

        return bestDiscard;
    }

    public record MeldPlan(List<List<Tile>> melds, int totalPoints) {
    }

    /**
     * Finds the maximum-point disjoint set of valid Runs and Groups in the given hand
     * using an exact multiset (tile-frequency) solver.
     * Supports duplicate tiles across multiple melds, identical runs, and 0/1/2 Okeys.
     */
    public static MeldPlan findBestMeldPlan(List<Tile> hand, TileColor okeyColor, int okeyNumber, boolean useOkeys) {
        List<Tile> okeyPool = new ArrayList<>();
        @SuppressWarnings("unchecked")
        List<Tile>[] pools = new List[52];
        for (int i = 0; i < 52; i++) pools[i] = new ArrayList<>();
        int[] counts = new int[52];

        for (Tile t : hand) {
            if (t.isOkey(okeyColor, okeyNumber)) {
                okeyPool.add(t);
            } else {
                int slot = t.effectiveColor(okeyColor).ordinal() * 13 + (t.effectiveNumber(okeyNumber) - 1);
                pools[slot].add(t);
                counts[slot]++;
            }
        }
        int okeyCount = useOkeys ? okeyPool.size() : 0;

        Map<String, MeldPattern> patternMap = new LinkedHashMap<>();

        // 1. Standard RUN patterns without Okeys (strictly 1..13, NO 12-13-1)
        for (int c = 0; c < 4; c++) {
            for (int s = 1; s <= 11; s++) {
                List<Integer> seq = new ArrayList<>();
                int pts = 0;
                for (int n = s; n <= 13; n++) {
                    int idx = c * 13 + (n - 1);
                    if (counts[idx] == 0) break;
                    seq.add(idx);
                    pts += n;
                    if (seq.size() >= 3) registerPattern(patternMap, seq, 0, pts);
                }
            }
        }

        // 2. Standard GROUP patterns without Okeys
        for (int num = 1; num <= 13; num++) {
            List<Integer> present = new ArrayList<>(4);
            for (int c = 0; c < 4; c++) {
                int idx = c * 13 + (num - 1);
                if (counts[idx] > 0) present.add(idx);
            }
            if (present.size() == 3) {
                registerPattern(patternMap, present, 0, num * 3);
            } else if (present.size() == 4) {
                registerPattern(patternMap, present, 0, num * 4);
                for (int skip = 0; skip < 4; skip++) {
                    List<Integer> sub = new ArrayList<>(3);
                    for (int i = 0; i < 4; i++) if (i != skip) sub.add(present.get(i));
                    registerPattern(patternMap, sub, 0, num * 3);
                }
            }
        }

        // 3. 1-Okey RUN & GROUP patterns (symmetric across all Okeys)
        if (okeyCount >= 1) {
            for (int c = 0; c < 4; c++) {
                for (int s = 1; s <= 11; s++) {
                    List<Integer> present = new ArrayList<>();
                    int missing = 0;
                    int pts = 0;
                    for (int n = s; n <= 13; n++) {
                        int idx = c * 13 + (n - 1);
                        pts += n;
                        if (counts[idx] > 0) {
                            present.add(idx);
                        } else {
                            missing++;
                            if (missing > 1) break;
                        }
                        int len = n - s + 1;
                        if (len >= 3 && missing == 1 && present.size() == len - 1) {
                            registerPattern(patternMap, present, 1, pts);
                        }
                    }
                }
            }
            for (int num = 1; num <= 13; num++) {
                List<Integer> present = new ArrayList<>(4);
                for (int c = 0; c < 4; c++) {
                    int idx = c * 13 + (num - 1);
                    if (counts[idx] > 0) present.add(idx);
                }
                for (int i = 0; i < present.size(); i++) {
                    for (int j = i + 1; j < present.size(); j++) {
                        registerPattern(patternMap, List.of(present.get(i), present.get(j)), 1, num * 3);
                    }
                }
                if (present.size() == 3) {
                    registerPattern(patternMap, present, 1, num * 4);
                } else if (present.size() == 4) {
                    for (int skip = 0; skip < 4; skip++) {
                        List<Integer> sub = new ArrayList<>(3);
                        for (int i = 0; i < 4; i++) if (i != skip) sub.add(present.get(i));
                        registerPattern(patternMap, sub, 1, num * 4);
                    }
                }
            }
        }

        // 4. 2-Okey combinations
        if (okeyCount >= 2) {
            for (int s = 0; s < 52; s++) {
                if (counts[s] > 0) {
                    int num = (s % 13) + 1;
                    registerPattern(patternMap, List.of(s), 2, num == 1 ? 6 : num * 3);
                }
            }
            for (int num = 1; num <= 13; num++) {
                List<Integer> present = new ArrayList<>(4);
                for (int c = 0; c < 4; c++) {
                    int idx = c * 13 + (num - 1);
                    if (counts[idx] > 0) present.add(idx);
                }
                for (int i = 0; i < present.size(); i++) {
                    for (int j = i + 1; j < present.size(); j++) {
                        registerPattern(patternMap, List.of(present.get(i), present.get(j)), 2, num * 4);
                    }
                }
            }
            for (int c = 0; c < 4; c++) {
                for (int s = 1; s <= 10; s++) {
                    List<Integer> present = new ArrayList<>();
                    int missing = 0;
                    int pts = 0;
                    for (int n = s; n <= 13; n++) {
                        int idx = c * 13 + (n - 1);
                        pts += n;
                        if (counts[idx] > 0) {
                            present.add(idx);
                        } else {
                            missing++;
                            if (missing > 2) break;
                        }
                        int len = n - s + 1;
                        if (len >= 4 && missing == 2 && present.size() == len - 2) {
                            registerPattern(patternMap, present, 2, pts);
                        }
                    }
                }
            }
        }

        List<MeldPattern> patterns = new ArrayList<>(patternMap.values());
        patterns.sort((a, b) -> {
            int cmp = Integer.compare(b.points, a.points);
            if (cmp != 0) return cmp;
            cmp = Integer.compare(a.okeyNeed, b.okeyNeed);
            if (cmp != 0) return cmp;
            return Integer.compare(b.tileCount, a.tileCount);
        });

        BestSearchState best = new BestSearchState();
        // Seed with greedy completion so upper bound is tight and no disjoint meld is missed
        greedyCompletePatterns(patterns, 0, new ArrayList<>(), counts, okeyCount, 0, 0, best);
        int[] workCounts = Arrays.copyOf(counts, 52);
        searchBestMultiset(patterns, 0, workCounts, okeyCount, new ArrayList<>(), 0, 0, best);

        // Materialize winning patterns back into concrete ordered Tile[] melds (LIFO prefers newly drawn tiles)
        List<List<Tile>> melds = new ArrayList<>();
        int totalPoints = 0;
        Deque<Tile> okeyDeque = new ArrayDeque<>(okeyPool);
        @SuppressWarnings("unchecked")
        Deque<Tile>[] poolDeques = new Deque[52];
        for (int i = 0; i < 52; i++) poolDeques[i] = new ArrayDeque<>(pools[i]);

        for (MeldPattern p : best.bestPatterns) {
            List<Tile> tiles = new ArrayList<>(p.tileCount);
            for (int s : p.slots) {
                Tile t = poolDeques[s].pollLast();
                if (t != null) tiles.add(t);
            }
            for (int k = 0; k < p.okeyNeed; k++) {
                Tile ok = okeyDeque.pollLast();
                if (ok != null) tiles.add(ok);
            }
            MeldValidator.ValidationResult vr = MeldValidator.validateRunOrGroup(tiles, okeyColor, okeyNumber);
            if (vr.valid()) {
                melds.add(vr.orderedTiles());
                totalPoints += vr.pointValue();
            }
        }
        return new MeldPlan(melds, totalPoints);
    }

    private static void registerPattern(Map<String, MeldPattern> map, List<Integer> slots, int okeyNeed, int points) {
        int[] arr = slots.stream().mapToInt(Integer::intValue).sorted().toArray();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(arr[i]);
        }
        sb.append('|').append(okeyNeed);
        String key = sb.toString();
        MeldPattern prev = map.get(key);
        if (prev == null || points > prev.points) {
            map.put(key, new MeldPattern(arr, okeyNeed, points, arr.length + okeyNeed));
        }
    }

    private static boolean canTakePattern(MeldPattern p, int[] counts, int okeyLeft) {
        if (okeyLeft < p.okeyNeed) return false;
        for (int s : p.slots) {
            if (counts[s] <= 0) return false;
        }
        return true;
    }

    private static void applyPattern(MeldPattern p, int[] counts, int delta) {
        for (int s : p.slots) counts[s] += delta;
    }

    private static void greedyCompletePatterns(
            List<MeldPattern> patterns,
            int startIdx,
            List<MeldPattern> current,
            int[] counts,
            int okeyLeft,
            int pts,
            int tileCount,
            BestSearchState best
    ) {
        int[] tmpCounts = Arrays.copyOf(counts, 52);
        int tmpOk = okeyLeft;
        int tmpPts = pts;
        int tmpTiles = tileCount;
        List<MeldPattern> extra = new ArrayList<>();
        for (int i = startIdx; i < patterns.size() && current.size() + extra.size() < 7; i++) {
            MeldPattern p = patterns.get(i);
            while (current.size() + extra.size() < 7 && canTakePattern(p, tmpCounts, tmpOk)) {
                applyPattern(p, tmpCounts, -1);
                tmpOk -= p.okeyNeed;
                tmpPts += p.points;
                tmpTiles += p.tileCount;
                extra.add(p);
            }
        }
        if (tmpPts > best.bestPoints || (tmpPts == best.bestPoints && tmpTiles > best.bestTileCount)) {
            best.bestPoints = tmpPts;
            best.bestTileCount = tmpTiles;
            best.bestPatterns = new ArrayList<>(current);
            best.bestPatterns.addAll(extra);
        }
    }

    private static void searchBestMultiset(
            List<MeldPattern> patterns,
            int index,
            int[] counts,
            int okeyLeft,
            List<MeldPattern> current,
            int currentPoints,
            int currentTiles,
            BestSearchState best
    ) {
        if (currentPoints > best.bestPoints || (currentPoints == best.bestPoints && currentTiles > best.bestTileCount)) {
            best.bestPoints = currentPoints;
            best.bestTileCount = currentTiles;
            best.bestPatterns = new ArrayList<>(current);
        }
        if (index >= patterns.size() || current.size() >= 7) {
            return;
        }
        best.nodesVisited++;
        if (best.nodesVisited > 12000) {
            greedyCompletePatterns(patterns, index, current, counts, okeyLeft, currentPoints, currentTiles, best);
            return;
        }

        // Upper bound pruning
        int maxPossible = currentPoints;
        int limit = Math.min(patterns.size(), index + (7 - current.size()));
        for (int i = index; i < limit; i++) {
            maxPossible += patterns.get(i).points;
        }
        if (maxPossible < best.bestPoints) {
            return;
        }

        MeldPattern p = patterns.get(index);
        if (canTakePattern(p, counts, okeyLeft)) {
            applyPattern(p, counts, -1);
            current.add(p);
            int nextIdx = canTakePattern(p, counts, okeyLeft - p.okeyNeed) ? index : index + 1;
            searchBestMultiset(patterns, nextIdx, counts, okeyLeft - p.okeyNeed, current,
                    currentPoints + p.points, currentTiles + p.tileCount, best);
            current.remove(current.size() - 1);
            applyPattern(p, counts, 1);
        }
        searchBestMultiset(patterns, index + 1, counts, okeyLeft, current, currentPoints, currentTiles, best);
    }

    /**
     * Finds all disjoint valid pairs in the given hand.
     */
    public static List<List<Tile>> findBestPairs(List<Tile> hand, TileColor okeyColor, int okeyNumber) {
        List<Tile> okeys = new ArrayList<>();
        Map<String, List<Tile>> grouped = new LinkedHashMap<>();
        for (Tile t : hand) {
            if (t.isOkey(okeyColor, okeyNumber)) {
                okeys.add(t);
            } else {
                String key = t.effectiveColor(okeyColor) + "-" + t.effectiveNumber(okeyNumber);
                grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(t);
            }
        }

        List<List<Tile>> pairs = new ArrayList<>();
        List<Tile> singles = new ArrayList<>();
        for (List<Tile> bucket : grouped.values()) {
            if (bucket.size() >= 2) {
                pairs.add(List.of(bucket.get(0), bucket.get(1)));
            } else {
                singles.add(bucket.get(0));
            }
        }

        // Use Okeys to complete pairs with highest single tiles
        singles.sort((a, b) -> Integer.compare(b.effectiveNumber(okeyNumber), a.effectiveNumber(okeyNumber)));
        int okeyIdx = 0;
        for (Tile s : singles) {
            if (okeyIdx >= okeys.size()) break;
            pairs.add(List.of(s, okeys.get(okeyIdx++)));
        }
        if (okeyIdx + 1 < okeys.size()) {
            pairs.add(List.of(okeys.get(okeyIdx), okeys.get(okeyIdx + 1)));
        }

        return pairs;
    }

    private static List<List<Integer>> toIdGroups(List<List<Tile>> groups) {
        List<List<Integer>> res = new ArrayList<>(groups.size());
        for (List<Tile> g : groups) {
            List<Integer> ids = new ArrayList<>(g.size());
            for (Tile t : g) ids.add(t.getId());
            res.add(ids);
        }
        return res;
    }

    private record MeldPattern(int[] slots, int okeyNeed, int points, int tileCount) {
    }

    private static class BestSearchState {
        int bestPoints = 0;
        int bestTileCount = 0;
        List<MeldPattern> bestPatterns = new ArrayList<>();
        int nodesVisited = 0;
    }
}
