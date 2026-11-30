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

        if (prevDiscard != null && diff != BotDifficulty.EASY) {
            boolean shouldTake = false;
            if (bot.isOpened()) {
                // Take if it can immediately lay off onto a table meld or is an Okey
                if (prevDiscard.isOkey(state.getOkeyColor(), state.getOkeyNumber())) {
                    shouldTake = true;
                } else {
                    for (Meld m : state.getTableMelds()) {
                        if (MeldValidator.validateLayOff(m, prevDiscard, state.getOkeyColor(), state.getOkeyNumber()).valid()) {
                            shouldTake = true;
                            break;
                        }
                    }
                }
            } else {
                // Not opened yet: only take if adding prevDiscard allows us to open >= 101 (or >= 5 pairs)
                List<Tile> simulated = new ArrayList<>(bot.getHand());
                simulated.add(prevDiscard);
                MeldPlan plan = findBestMeldPlan(simulated, state.getOkeyColor(), state.getOkeyNumber(), diff == BotDifficulty.HARD);
                if (plan.totalPoints() >= OkeyGameEngine.MIN_OPEN_POINTS) {
                    shouldTake = true;
                } else {
                    List<List<Tile>> pairs = findBestPairs(simulated, state.getOkeyColor(), state.getOkeyNumber());
                    if (pairs.size() >= OkeyGameEngine.MIN_OPEN_PAIRS) {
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
            // Try opening with runs/groups >= 101
            // Hard bots first try opening WITHOUT spending an Okey if possible
            MeldPlan plan = null;
            if (diff == BotDifficulty.HARD) {
                List<Tile> withoutOkeys = bot.getHand().stream()
                        .filter(t -> !t.isOkey(okeyColor, okeyNumber))
                        .toList();
                MeldPlan noOkeyPlan = findBestMeldPlan(withoutOkeys, okeyColor, okeyNumber, true);
                if (noOkeyPlan.totalPoints() >= OkeyGameEngine.MIN_OPEN_POINTS) {
                    plan = noOkeyPlan;
                }
            }
            if (plan == null) {
                plan = findBestMeldPlan(bot.getHand(), okeyColor, okeyNumber, diff != BotDifficulty.EASY);
            }

            if (plan.totalPoints() >= OkeyGameEngine.MIN_OPEN_POINTS) {
                List<List<Integer>> groups = toIdGroups(plan.melds());
                engine.openMelds(state, seat, groups);
                if (state.getPhase() != TurnPhase.PLAY_OR_DISCARD) return;
            } else {
                // Try opening by pairs (>= 5 pairs)
                List<List<Tile>> pairs = findBestPairs(bot.getHand(), okeyColor, okeyNumber);
                int minPairs = (diff == BotDifficulty.EASY) ? 6 : OkeyGameEngine.MIN_OPEN_PAIRS;
                if (pairs.size() >= minPairs) {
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
            // Easy: pick randomly among non-meld tiles
            MeldPlan currentMelds = findBestMeldPlan(hand, okeyColor, okeyNumber, false);
            Set<Integer> meldIds = new HashSet<>();
            for (List<Tile> m : currentMelds.melds()) {
                for (Tile t : m) meldIds.add(t.getId());
            }
            List<Tile> loose = candidates.stream().filter(t -> !meldIds.contains(t.getId())).toList();
            List<Tile> pool = loose.isEmpty() ? candidates : loose;
            return pool.get(rng.nextInt(pool.size()));
        }

        // MEDIUM & HARD: evaluate keep-value of each tile; discard the lowest keep-value tile
        MeldPlan currentMelds = findBestMeldPlan(hand, okeyColor, okeyNumber, true);
        Set<Integer> meldIds = new HashSet<>();
        for (List<Tile> m : currentMelds.melds()) {
            for (Tile t : m) meldIds.add(t.getId());
        }

        int nextSeat = state.getNextSeat(seat);
        PlayerState nextPlayer = state.getPlayer(nextSeat);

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

            // HARD: avoid discarding a tile that can be immediately laid off on the table by the next player
            if (diff == BotDifficulty.HARD && nextPlayer.isOpened()) {
                for (Meld m : state.getTableMelds()) {
                    if (MeldValidator.validateLayOff(m, t, okeyColor, okeyNumber).valid()) {
                        keepScore += 45; // Penalize discarding useful lay-off tiles
                        break;
                    }
                }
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
     * Finds a high-value disjoint set of valid Runs and Groups in the given hand.
     */
    public static MeldPlan findBestMeldPlan(List<Tile> hand, TileColor okeyColor, int okeyNumber, boolean useOkeys) {
        List<Tile> okeys = new ArrayList<>();
        List<Tile> regulars = new ArrayList<>();
        for (Tile t : hand) {
            if (t.isOkey(okeyColor, okeyNumber)) {
                okeys.add(t);
            } else {
                regulars.add(t);
            }
        }

        List<CandidateMeld> candidates = new ArrayList<>();

        // 1. Generate all valid RUN candidates (without Okeys)
        Map<TileColor, Map<Integer, List<Tile>>> byColorNum = new EnumMap<>(TileColor.class);
        for (TileColor c : TileColor.values()) {
            byColorNum.put(c, new HashMap<>());
        }
        for (Tile t : regulars) {
            byColorNum.get(t.effectiveColor(okeyColor))
                    .computeIfAbsent(t.effectiveNumber(okeyNumber), k -> new ArrayList<>())
                    .add(t);
        }

        for (TileColor c : TileColor.values()) {
            Map<Integer, List<Tile>> numMap = byColorNum.get(c);
            for (int start = 1; start <= 12; start++) {
                List<Tile> seq = new ArrayList<>();
                for (int n = start; n <= 13; n++) {
                    List<Tile> bucket = numMap.get(n);
                    if (bucket == null || bucket.isEmpty()) break;
                    seq.add(bucket.get(0));
                    if (seq.size() >= 3) {
                        addValidatedCandidate(candidates, seq, okeyColor, okeyNumber);
                    }
                }
                // Check 12-13-1 wrap
                if (start <= 12 && numMap.containsKey(13) && numMap.containsKey(1)) {
                    boolean allPresent = true;
                    List<Tile> wrap = new ArrayList<>();
                    for (int n = start; n <= 13; n++) {
                        List<Tile> b = numMap.get(n);
                        if (b == null || b.isEmpty()) {
                            allPresent = false;
                            break;
                        }
                        wrap.add(b.get(0));
                    }
                    if (allPresent) {
                        wrap.add(numMap.get(1).get(0));
                        if (wrap.size() >= 3 && wrap.size() <= 13) {
                            addValidatedCandidate(candidates, wrap, okeyColor, okeyNumber);
                        }
                    }
                }
            }
        }

        // 2. Generate all valid GROUP candidates (without Okeys)
        for (int num = 1; num <= 13; num++) {
            List<Tile> distinctColors = new ArrayList<>();
            for (TileColor c : TileColor.values()) {
                List<Tile> bucket = byColorNum.get(c).get(num);
                if (bucket != null && !bucket.isEmpty()) {
                    distinctColors.add(bucket.get(0));
                }
            }
            if (distinctColors.size() == 3) {
                addValidatedCandidate(candidates, distinctColors, okeyColor, okeyNumber);
            } else if (distinctColors.size() == 4) {
                addValidatedCandidate(candidates, distinctColors, okeyColor, okeyNumber);
                // Also add 3-subsets in case 1 tile is needed for a high-value run
                for (int skip = 0; skip < 4; skip++) {
                    List<Tile> sub = new ArrayList<>(3);
                    for (int i = 0; i < 4; i++) {
                        if (i != skip) sub.add(distinctColors.get(i));
                    }
                    addValidatedCandidate(candidates, sub, okeyColor, okeyNumber);
                }
            }
        }

        // 3. If Okeys are available and allowed, generate 1-Okey augmented runs and groups
        if (useOkeys && !okeys.isEmpty()) {
            Tile okey1 = okeys.get(0);
            // 2-tile runs + 1 Okey
            for (TileColor c : TileColor.values()) {
                Map<Integer, List<Tile>> numMap = byColorNum.get(c);
                for (int n = 1; n <= 12; n++) {
                    if (numMap.containsKey(n) && numMap.containsKey(n + 1)) {
                        addValidatedCandidate(candidates, List.of(numMap.get(n).get(0), numMap.get(n + 1).get(0), okey1), okeyColor, okeyNumber);
                    }
                    if (n <= 11 && numMap.containsKey(n) && numMap.containsKey(n + 2)) {
                        addValidatedCandidate(candidates, List.of(numMap.get(n).get(0), numMap.get(n + 2).get(0), okey1), okeyColor, okeyNumber);
                    }
                }
            }
            // 2-tile groups + 1 Okey
            for (int num = 1; num <= 13; num++) {
                List<Tile> distinctColors = new ArrayList<>();
                for (TileColor c : TileColor.values()) {
                    List<Tile> bucket = byColorNum.get(c).get(num);
                    if (bucket != null && !bucket.isEmpty()) {
                        distinctColors.add(bucket.get(0));
                    }
                }
                if (distinctColors.size() >= 2) {
                    for (int i = 0; i < distinctColors.size(); i++) {
                        for (int j = i + 1; j < distinctColors.size(); j++) {
                            addValidatedCandidate(candidates, List.of(distinctColors.get(i), distinctColors.get(j), okey1), okeyColor, okeyNumber);
                        }
                    }
                }
            }
        }

        // Sort candidates by point value descending for fast branch-and-bound
        candidates.sort((a, b) -> Integer.compare(b.points, a.points));

        // Deduplicate candidates with identical tile-id sets
        List<CandidateMeld> uniqueCandidates = new ArrayList<>();
        Set<Set<Integer>> seenSets = new HashSet<>();
        for (CandidateMeld cm : candidates) {
            if (seenSets.add(cm.ids)) {
                uniqueCandidates.add(cm);
            }
        }

        // Bounded DFS to find maximum-point disjoint meld combination
        BestSearchState best = new BestSearchState();
        searchBestDisjoint(uniqueCandidates, 0, new HashSet<>(), new ArrayList<>(), 0, best, 0);
        return new MeldPlan(best.bestMelds, best.bestPoints);
    }

    private static void searchBestDisjoint(
            List<CandidateMeld> candidates,
            int index,
            Set<Integer> usedIds,
            List<List<Tile>> current,
            int currentPoints,
            BestSearchState best,
            int depth
    ) {
        if (currentPoints > best.bestPoints) {
            best.bestPoints = currentPoints;
            best.bestMelds = new ArrayList<>(current);
        }
        best.nodesVisited++;
        if (index >= candidates.size() || depth >= 7 || best.nodesVisited > 4000) {
            return;
        }

        // Upper bound pruning
        int maxPossible = currentPoints;
        for (int i = index; i < Math.min(candidates.size(), index + (7 - depth)); i++) {
            maxPossible += candidates.get(i).points;
        }
        if (maxPossible <= best.bestPoints) {
            return;
        }

        CandidateMeld cm = candidates.get(index);
        boolean conflict = false;
        for (Integer id : cm.ids) {
            if (usedIds.contains(id)) {
                conflict = true;
                break;
            }
        }

        if (!conflict) {
            usedIds.addAll(cm.ids);
            current.add(cm.tiles);
            searchBestDisjoint(candidates, index + 1, usedIds, current, currentPoints + cm.points, best, depth + 1);
            current.remove(current.size() - 1);
            usedIds.removeAll(cm.ids);
        }

        searchBestDisjoint(candidates, index + 1, usedIds, current, currentPoints, best, depth);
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

    private static void addValidatedCandidate(List<CandidateMeld> list, List<Tile> tiles, TileColor okeyColor, int okeyNumber) {
        MeldValidator.ValidationResult res = MeldValidator.validateRunOrGroup(tiles, okeyColor, okeyNumber);
        if (res.valid()) {
            Set<Integer> ids = new HashSet<>();
            for (Tile t : res.orderedTiles()) ids.add(t.getId());
            list.add(new CandidateMeld(res.orderedTiles(), ids, res.pointValue()));
        }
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

    private record CandidateMeld(List<Tile> tiles, Set<Integer> ids, int points) {
    }

    private static class BestSearchState {
        int bestPoints = 0;
        List<List<Tile>> bestMelds = new ArrayList<>();
        int nodesVisited = 0;
    }
}
