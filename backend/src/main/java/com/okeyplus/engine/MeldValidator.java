package com.okeyplus.engine;

import java.util.*;

/**
 * Pure, stateless validator and point calculator for classic 101 Okey melds:
 * - Runs (Seri Per): same color, consecutive numbers, min 3, supports 12-13-1 wrap (not 13-1-2).
 * - Groups (Grup Per): same number, 3 or 4 distinct colors.
 * - Pairs (Çift): 2 identical tiles (or with Okey substitution).
 */
public final class MeldValidator {

    private MeldValidator() {
    }

    public record ValidationResult(
            boolean valid,
            MeldType type,
            List<Tile> orderedTiles,
            int pointValue,
            String error
    ) {
        public static ValidationResult invalid(String error) {
            return new ValidationResult(false, null, List.of(), 0, error);
        }

        public static ValidationResult ok(MeldType type, List<Tile> orderedTiles, int pointValue) {
            return new ValidationResult(true, type, orderedTiles, pointValue, null);
        }
    }

    /**
     * Validates a candidate meld as either a RUN or a GROUP (used for 101 opening and laying off).
     * If both are theoretically possible (e.g. 1 normal tile + 2 Okeys), chooses the higher point value.
     */
    public static ValidationResult validateRunOrGroup(List<Tile> tiles, TileColor okeyColor, int okeyNumber) {
        if (tiles == null || tiles.size() < 3) {
            return ValidationResult.invalid("Bir per en az 3 taştan oluşmalıdır.");
        }
        if (hasDuplicateIds(tiles)) {
            return ValidationResult.invalid("Aynı taş bir per içinde birden fazla kez kullanılamaz.");
        }

        ValidationResult run = validateRun(tiles, okeyColor, okeyNumber);
        ValidationResult group = validateGroup(tiles, okeyColor, okeyNumber);

        if (run.valid() && group.valid()) {
            return run.pointValue() >= group.pointValue() ? run : group;
        }
        if (run.valid()) return run;
        if (group.valid()) return group;
        return ValidationResult.invalid("Geçersiz per: taşlar seri veya grup kurallarına uymuyor.");
    }

    /**
     * Validates a Run (Seri Per): same color, consecutive numbers, length 3..13.
     * Supports wrapping at 13 -> 1 (e.g., 12-13-1), but never 13-1-2.
     * Okey tiles substitute for missing slots and take the numeric value of the replaced slot.
     */
    public static ValidationResult validateRun(List<Tile> tiles, TileColor okeyColor, int okeyNumber) {
        if (tiles == null || tiles.size() < 3 || tiles.size() > 13) {
            return ValidationResult.invalid("Seri per 3 ile 13 taş arasında olmalıdır.");
        }
        if (hasDuplicateIds(tiles)) {
            return ValidationResult.invalid("Tekrarlanan taş kimliği.");
        }

        List<Tile> okeys = new ArrayList<>();
        List<Tile> regulars = new ArrayList<>();
        for (Tile t : tiles) {
            if (t.isOkey(okeyColor, okeyNumber)) {
                okeys.add(t);
            } else {
                regulars.add(t);
            }
        }

        if (regulars.isEmpty()) {
            return ValidationResult.invalid("En az bir normal taş gereklidir.");
        }

        TileColor runColor = regulars.get(0).effectiveColor(okeyColor);
        Map<Integer, Tile> numberToTile = new HashMap<>();
        for (Tile t : regulars) {
            if (t.effectiveColor(okeyColor) != runColor) {
                return ValidationResult.invalid("Seri perdeki tüm taşlar aynı renkte olmalıdır.");
            }
            int num = t.effectiveNumber(okeyNumber);
            if (numberToTile.containsKey(num)) {
                return ValidationResult.invalid("Seri perde aynı sayıdan iki taş olamaz.");
            }
            numberToTile.put(num, t);
        }

        int len = tiles.size();
        ValidationResult best = null;

        // 1) Standard runs: start .. start + len - 1 (within 1..13)
        for (int start = 1; start + len - 1 <= 13; start++) {
            List<Integer> seq = new ArrayList<>(len);
            for (int n = start; n < start + len; n++) {
                seq.add(n);
            }
            ValidationResult candidate = matchSequence(seq, numberToTile, okeys);
            if (candidate != null && (best == null || candidate.pointValue() > best.pointValue())) {
                best = candidate;
            }
        }

        // 2) Wrap-around run ending with 13, 1: (15 - len) .. 13, 1
        // Example len=3 -> 12, 13, 1; len=4 -> 11, 12, 13, 1
        if (len <= 13) {
            int start = 15 - len; // for len=3 -> 12; for len=13 -> 2
            if (start >= 2) {
                List<Integer> seq = new ArrayList<>(len);
                for (int n = start; n <= 13; n++) {
                    seq.add(n);
                }
                seq.add(1);
                ValidationResult candidate = matchSequence(seq, numberToTile, okeys);
                if (candidate != null && (best == null || candidate.pointValue() > best.pointValue())) {
                    best = candidate;
                }
            }
        }

        if (best != null) {
            return best;
        }
        return ValidationResult.invalid("Taşlar ardışık bir seri oluşturmuyor.");
    }

    private static ValidationResult matchSequence(List<Integer> seq, Map<Integer, Tile> numberToTile, List<Tile> okeys) {
        // Every regular tile must appear in seq
        for (Integer regNum : numberToTile.keySet()) {
            if (!seq.contains(regNum)) {
                return null;
            }
        }
        int missing = seq.size() - numberToTile.size();
        if (missing != okeys.size()) {
            return null;
        }

        List<Tile> ordered = new ArrayList<>(seq.size());
        int okeyIdx = 0;
        int points = 0;
        for (int n : seq) {
            Tile t = numberToTile.get(n);
            if (t != null) {
                ordered.add(t);
            } else {
                ordered.add(okeys.get(okeyIdx++));
            }
            points += n;
        }
        return ValidationResult.ok(MeldType.RUN, ordered, points);
    }

    /**
     * Validates a Group (Grup Per): 3 or 4 tiles of the same number with distinct colors.
     */
    public static ValidationResult validateGroup(List<Tile> tiles, TileColor okeyColor, int okeyNumber) {
        if (tiles == null || tiles.size() < 3 || tiles.size() > 4) {
            return ValidationResult.invalid("Grup per 3 veya 4 taştan oluşmalıdır.");
        }
        if (hasDuplicateIds(tiles)) {
            return ValidationResult.invalid("Tekrarlanan taş kimliği.");
        }

        List<Tile> okeys = new ArrayList<>();
        List<Tile> regulars = new ArrayList<>();
        for (Tile t : tiles) {
            if (t.isOkey(okeyColor, okeyNumber)) {
                okeys.add(t);
            } else {
                regulars.add(t);
            }
        }

        if (regulars.isEmpty()) {
            return ValidationResult.invalid("En az bir normal taş gereklidir.");
        }

        int targetNum = regulars.get(0).effectiveNumber(okeyNumber);
        Set<TileColor> seenColors = new HashSet<>();
        for (Tile t : regulars) {
            if (t.effectiveNumber(okeyNumber) != targetNum) {
                return ValidationResult.invalid("Grup perdeki tüm taşlar aynı sayıda olmalıdır.");
            }
            TileColor c = t.effectiveColor(okeyColor);
            if (!seenColors.add(c)) {
                return ValidationResult.invalid("Grup perde aynı renkten iki taş olamaz.");
            }
        }

        List<Tile> ordered = new ArrayList<>(regulars);
        ordered.sort(Comparator.comparing(t -> t.effectiveColor(okeyColor)));
        ordered.addAll(okeys);

        int points = targetNum * tiles.size();
        return ValidationResult.ok(MeldType.GROUP, ordered, points);
    }

    /**
     * Validates a Pair (Çift): 2 tiles of identical color and number (or Okey substitution).
     */
    public static ValidationResult validatePair(List<Tile> tiles, TileColor okeyColor, int okeyNumber) {
        if (tiles == null || tiles.size() != 2) {
            return ValidationResult.invalid("Çift tam olarak 2 taştan oluşmalıdır.");
        }
        if (hasDuplicateIds(tiles)) {
            return ValidationResult.invalid("Aynı taş çift oluşturamaz.");
        }

        Tile a = tiles.get(0);
        Tile b = tiles.get(1);
        boolean aOkey = a.isOkey(okeyColor, okeyNumber);
        boolean bOkey = b.isOkey(okeyColor, okeyNumber);

        if (aOkey && bOkey) {
            return ValidationResult.ok(MeldType.PAIR, List.of(a, b), okeyNumber * 2);
        }
        if (aOkey) {
            int num = b.effectiveNumber(okeyNumber);
            return ValidationResult.ok(MeldType.PAIR, List.of(b, a), num * 2);
        }
        if (bOkey) {
            int num = a.effectiveNumber(okeyNumber);
            return ValidationResult.ok(MeldType.PAIR, List.of(a, b), num * 2);
        }

        if (a.effectiveColor(okeyColor) == b.effectiveColor(okeyColor)
                && a.effectiveNumber(okeyNumber) == b.effectiveNumber(okeyNumber)) {
            return ValidationResult.ok(MeldType.PAIR, List.of(a, b), a.effectiveNumber(okeyNumber) * 2);
        }

        return ValidationResult.invalid("Çift için iki taşın rengi ve sayısı aynı olmalıdır.");
    }

    /**
     * Checks if a single tile can be laid off onto an existing table meld (RUN or GROUP).
     */
    public static ValidationResult validateLayOff(Meld existingMeld, Tile tile, TileColor okeyColor, int okeyNumber) {
        if (existingMeld == null || tile == null) {
            return ValidationResult.invalid("Geçersiz taş işleme isteği.");
        }
        if (existingMeld.getType() == MeldType.PAIR) {
            return ValidationResult.invalid("Çift perlerin üzerine tek taş işlenemez.");
        }
        List<Tile> combined = new ArrayList<>(existingMeld.getTiles());
        combined.add(tile);

        if (existingMeld.getType() == MeldType.RUN) {
            return validateRun(combined, okeyColor, okeyNumber);
        } else {
            return validateGroup(combined, okeyColor, okeyNumber);
        }
    }

    /**
     * Attempts to swap a real tile from hand with an Okey currently sitting inside a table meld.
     * Returns the swapped Okey tile and the updated meld validation if valid, or empty if not possible.
     */
    public static Optional<OkeySwapResult> trySwapOkey(Meld existingMeld, Tile replacement, TileColor okeyColor, int okeyNumber) {
        if (existingMeld == null || replacement == null || replacement.isOkey(okeyColor, okeyNumber)) {
            return Optional.empty();
        }
        if (existingMeld.getType() == MeldType.PAIR) {
            return Optional.empty();
        }
        List<Tile> currentTiles = existingMeld.getTiles();
        for (int i = 0; i < currentTiles.size(); i++) {
            Tile candidateOkey = currentTiles.get(i);
            if (!candidateOkey.isOkey(okeyColor, okeyNumber)) {
                continue;
            }
            List<Tile> swapped = new ArrayList<>(currentTiles);
            swapped.set(i, replacement);
            ValidationResult res = existingMeld.getType() == MeldType.RUN
                    ? validateRun(swapped, okeyColor, okeyNumber)
                    : validateGroup(swapped, okeyColor, okeyNumber);
            // Must preserve exact same meld size and remain valid with the same point value (or valid exact slot match)
            if (res.valid() && res.pointValue() == existingMeld.getPointValue()) {
                return Optional.of(new OkeySwapResult(candidateOkey, res));
            }
        }
        return Optional.empty();
    }

    public record OkeySwapResult(Tile reclaimedOkey, ValidationResult updatedMeld) {
    }

    private static boolean hasDuplicateIds(List<Tile> tiles) {
        Set<Integer> ids = new HashSet<>();
        for (Tile t : tiles) {
            if (t == null || !ids.add(t.getId())) {
                return true;
            }
        }
        return false;
    }
}
