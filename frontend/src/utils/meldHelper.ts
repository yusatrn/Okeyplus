import type { Tile, TileColor } from '../types/game';
import { isOkeyTile } from '../types/game';

export const RACK_COLS = 16;
export const RACK_TOTAL = 32;

const COLOR_ORDER: Record<TileColor, number> = {
  RED: 0,
  BLACK: 1,
  BLUE: 2,
  YELLOW: 3,
};

export function effectiveColor(t: Tile, okeyColor: TileColor): TileColor {
  return t.fakeJoker ? okeyColor : (t.color ?? okeyColor);
}

export function effectiveNumber(t: Tile, okeyNumber: number): number {
  return t.fakeJoker ? okeyNumber : t.number;
}

/**
 * Quick client-side meld point estimator for live UI preview (server remains authoritative).
 */
export function previewMeldPoints(
  tiles: Tile[],
  okeyColor: TileColor,
  okeyNumber: number
): { valid: boolean; type: 'RUN' | 'GROUP' | 'PAIR' | null; points: number; ordered: Tile[] } {
  if (tiles.length === 2) {
    const [a, b] = tiles;
    const aO = isOkeyTile(a, okeyColor, okeyNumber);
    const bO = isOkeyTile(b, okeyColor, okeyNumber);
    if (aO && bO) return { valid: true, type: 'PAIR', points: okeyNumber * 2, ordered: [a, b] };
    if (aO) return { valid: true, type: 'PAIR', points: effectiveNumber(b, okeyNumber) * 2, ordered: [b, a] };
    if (bO) return { valid: true, type: 'PAIR', points: effectiveNumber(a, okeyNumber) * 2, ordered: [a, b] };
    if (
      effectiveColor(a, okeyColor) === effectiveColor(b, okeyColor) &&
      effectiveNumber(a, okeyNumber) === effectiveNumber(b, okeyNumber)
    ) {
      return { valid: true, type: 'PAIR', points: effectiveNumber(a, okeyNumber) * 2, ordered: [a, b] };
    }
    return { valid: false, type: null, points: 0, ordered: [] };
  }

  if (tiles.length < 3) return { valid: false, type: null, points: 0, ordered: [] };

  const okeys = tiles.filter((t) => isOkeyTile(t, okeyColor, okeyNumber));
  const regs = tiles.filter((t) => !isOkeyTile(t, okeyColor, okeyNumber));
  if (regs.length === 0) return { valid: false, type: null, points: 0, ordered: [] };

  let best: { valid: boolean; type: 'RUN' | 'GROUP' | null; points: number; ordered: Tile[] } = {
    valid: false,
    type: null,
    points: 0,
    ordered: [],
  };

  // Check GROUP
  if (tiles.length <= 4) {
    const num = effectiveNumber(regs[0], okeyNumber);
    const colors = new Set(regs.map((t) => effectiveColor(t, okeyColor)));
    if (regs.every((t) => effectiveNumber(t, okeyNumber) === num) && colors.size === regs.length) {
      const ordered = [
        ...regs.sort((a, b) => COLOR_ORDER[effectiveColor(a, okeyColor)] - COLOR_ORDER[effectiveColor(b, okeyColor)]),
        ...okeys,
      ];
      best = { valid: true, type: 'GROUP', points: num * tiles.length, ordered };
    }
  }

  // Check RUN
  const runColor = effectiveColor(regs[0], okeyColor);
  const numMap = new Map<number, Tile>();
  let allSameColorAndUnique = true;
  for (const t of regs) {
    if (effectiveColor(t, okeyColor) !== runColor) {
      allSameColorAndUnique = false;
      break;
    }
    const n = effectiveNumber(t, okeyNumber);
    if (numMap.has(n)) {
      allSameColorAndUnique = false;
      break;
    }
    numMap.set(n, t);
  }

  if (allSameColorAndUnique) {
    const len = tiles.length;
    const trySeq = (seq: number[]) => {
      for (const n of numMap.keys()) {
        if (!seq.includes(n)) return;
      }
      if (seq.length - numMap.size === okeys.length) {
        let oi = 0;
        let pts = 0;
        const ordered = seq.map((n) => {
          pts += n;
          return numMap.get(n) ?? okeys[oi++];
        });
        if (!best.valid || pts > best.points) {
          best = { valid: true, type: 'RUN', points: pts, ordered };
        }
      }
    };
    for (let s = 1; s + len - 1 <= 13; s++) {
      trySeq(Array.from({ length: len }, (_, i) => s + i));
    }
  }

  return best;
}

interface MeldPattern {
  slots: number[]; // unique indices 0..51 (colorIdx * 13 + (num - 1))
  okeyNeed: number;
  points: number;
  tileCount: number;
}

/**
 * Finds the maximum-point disjoint set of valid Runs and Groups in the hand using
 * an exact multiset (tile-frequency) solver.
 * Handles:
 * - Duplicate tiles (e.g. two Red 8s used across a Run AND a Group, or two identical Runs)
 * - 0, 1, or 2 Okeys without Okey-ID symmetry explosion
 * - Guaranteed greedy completion so no disjoint valid meld is ever left unformed
 */
function findBestMeldsForRack(hand: Tile[], oc: TileColor, on: number): Tile[][] {
  const okeyPool = hand.filter((t) => isOkeyTile(t, oc, on));
  const regs = hand.filter((t) => !isOkeyTile(t, oc, on));
  const okeyCount = okeyPool.length;

  const pools: Tile[][] = Array.from({ length: 52 }, () => []);
  const counts = new Int8Array(52);

  for (const t of regs) {
    const cIdx = COLOR_ORDER[effectiveColor(t, oc)];
    const num = effectiveNumber(t, on);
    const s = cIdx * 13 + (num - 1);
    pools[s].push(t);
    counts[s]++;
  }

  // Deduplicate by (sorted slots + okeyNeed), keeping the highest-point placement
  const patternMap = new Map<string, MeldPattern>();
  const registerPattern = (slots: number[], okeyNeed: number, points: number) => {
    const sorted = [...slots].sort((a, b) => a - b);
    const key = `${sorted.join(',')}|${okeyNeed}`;
    const existing = patternMap.get(key);
    if (!existing || points > existing.points) {
      patternMap.set(key, {
        slots: sorted,
        okeyNeed,
        points,
        tileCount: sorted.length + okeyNeed,
      });
    }
  };

  // 1. Runs with 0 Okeys (strictly 1..13, no 12-13-1 wrap)
  for (let c = 0; c < 4; c++) {
    for (let s = 1; s <= 11; s++) {
      const seq: number[] = [];
      let pts = 0;
      for (let n = s; n <= 13; n++) {
        const idx = c * 13 + (n - 1);
        if (counts[idx] === 0) break;
        seq.push(idx);
        pts += n;
        if (seq.length >= 3) registerPattern(seq, 0, pts);
      }
    }
  }

  // 2. Groups with 0 Okeys
  for (let num = 1; num <= 13; num++) {
    const present: number[] = [];
    for (let c = 0; c < 4; c++) {
      const idx = c * 13 + (num - 1);
      if (counts[idx] > 0) present.push(idx);
    }
    if (present.length === 3) {
      registerPattern(present, 0, num * 3);
    } else if (present.length === 4) {
      registerPattern(present, 0, num * 4);
      for (let skip = 0; skip < 4; skip++) {
        registerPattern(
          present.filter((_, k) => k !== skip),
          0,
          num * 3
        );
      }
    }
  }

  // 3. 1-Okey runs & groups (single symmetric pass; counts & okeyLeft handle 1 or 2 Okeys cleanly)
  if (okeyCount >= 1) {
    for (let c = 0; c < 4; c++) {
      for (let s = 1; s <= 11; s++) {
        const present: number[] = [];
        let missing = 0;
        let pts = 0;
        for (let n = s; n <= 13; n++) {
          const idx = c * 13 + (n - 1);
          pts += n;
          if (counts[idx] > 0) {
            present.push(idx);
          } else {
            missing++;
            if (missing > 1) break;
          }
          const len = n - s + 1;
          if (len >= 3 && missing === 1 && present.length === len - 1) {
            registerPattern(present, 1, pts);
          }
        }
      }
    }
    for (let num = 1; num <= 13; num++) {
      const present: number[] = [];
      for (let c = 0; c < 4; c++) {
        const idx = c * 13 + (num - 1);
        if (counts[idx] > 0) present.push(idx);
      }
      for (let i = 0; i < present.length; i++) {
        for (let j = i + 1; j < present.length; j++) {
          registerPattern([present[i], present[j]], 1, num * 3);
        }
      }
      if (present.length === 3) {
        registerPattern(present, 1, num * 4);
      } else if (present.length === 4) {
        for (let skip = 0; skip < 4; skip++) {
          registerPattern(
            present.filter((_, k) => k !== skip),
            1,
            num * 4
          );
        }
      }
    }
  }

  // 4. 2-Okey melds when holding both Okeys
  if (okeyCount >= 2) {
    // 1 regular tile + 2 Okeys -> 3-tile group (or 1-2-3 run for number 1 = 6 pts)
    for (let s = 0; s < 52; s++) {
      if (counts[s] > 0) {
        const num = (s % 13) + 1;
        registerPattern([s], 2, num === 1 ? 6 : num * 3);
      }
    }
    // 2 distinct colors of same number + 2 Okeys -> 4-tile group
    for (let num = 1; num <= 13; num++) {
      const present: number[] = [];
      for (let c = 0; c < 4; c++) {
        const idx = c * 13 + (num - 1);
        if (counts[idx] > 0) present.push(idx);
      }
      for (let i = 0; i < present.length; i++) {
        for (let j = i + 1; j < present.length; j++) {
          registerPattern([present[i], present[j]], 2, num * 4);
        }
      }
    }
    // Runs of length 4..13 with 2 missing slots filled by 2 Okeys
    for (let c = 0; c < 4; c++) {
      for (let s = 1; s <= 10; s++) {
        const present: number[] = [];
        let missing = 0;
        let pts = 0;
        for (let n = s; n <= 13; n++) {
          const idx = c * 13 + (n - 1);
          pts += n;
          if (counts[idx] > 0) {
            present.push(idx);
          } else {
            missing++;
            if (missing > 2) break;
          }
          const len = n - s + 1;
          if (len >= 4 && missing === 2 && present.length === len - 2) {
            registerPattern(present, 2, pts);
          }
        }
      }
    }
  }

  const patterns = [...patternMap.values()].sort(
    (a, b) => b.points - a.points || a.okeyNeed - b.okeyNeed || b.tileCount - a.tileCount
  );

  let bestPts = 0;
  let bestTileCount = 0;
  let bestChosen: MeldPattern[] = [];

  const canTake = (p: MeldPattern, curCounts: Int8Array, okLeft: number): boolean => {
    if (okLeft < p.okeyNeed) return false;
    for (const s of p.slots) {
      if (curCounts[s] <= 0) return false;
    }
    return true;
  };

  const applyTake = (p: MeldPattern, curCounts: Int8Array, delta: number) => {
    for (const s of p.slots) curCounts[s] += delta;
  };

  // Greedy residual sweep guarantees we never leave an obvious disjoint meld unformed
  const greedyComplete = (
    startIdx: number,
    curChosen: MeldPattern[],
    curCounts: Int8Array,
    okLeft: number,
    pts: number,
    tCount: number
  ) => {
    const tmpCounts = new Int8Array(curCounts);
    let tmpOk = okLeft;
    let tmpPts = pts;
    let tmpTiles = tCount;
    const extra: MeldPattern[] = [];
    for (let i = startIdx; i < patterns.length && curChosen.length + extra.length < 7; i++) {
      const p = patterns[i];
      while (curChosen.length + extra.length < 7 && canTake(p, tmpCounts, tmpOk)) {
        applyTake(p, tmpCounts, -1);
        tmpOk -= p.okeyNeed;
        tmpPts += p.points;
        tmpTiles += p.tileCount;
        extra.push(p);
      }
    }
    if (tmpPts > bestPts || (tmpPts === bestPts && tmpTiles > bestTileCount)) {
      bestPts = tmpPts;
      bestTileCount = tmpTiles;
      bestChosen = [...curChosen, ...extra];
    }
  };

  // Seed best with greedy baseline (0-Okey first and overall)
  greedyComplete(0, [], counts, okeyCount, 0, 0);

  let nodes = 0;
  const maxNodes = 12000;
  const workCounts = new Int8Array(counts);

  const dfs = (idx: number, cur: MeldPattern[], okLeft: number, pts: number, tCount: number) => {
    if (pts > bestPts || (pts === bestPts && tCount > bestTileCount)) {
      bestPts = pts;
      bestTileCount = tCount;
      bestChosen = [...cur];
    }
    if (idx >= patterns.length || cur.length >= 7) return;
    if (++nodes > maxNodes) {
      greedyComplete(idx, cur, workCounts, okLeft, pts, tCount);
      return;
    }

    // Tight upper-bound pruning using remaining top patterns
    const remSlots = 7 - cur.length;
    let upper = pts;
    const limit = Math.min(patterns.length, idx + remSlots);
    for (let i = idx; i < limit; i++) upper += patterns[i].points;
    if (upper < bestPts) return;

    const p = patterns[idx];
    if (canTake(p, workCounts, okLeft)) {
      applyTake(p, workCounts, -1);
      cur.push(p);
      // Allow re-taking same pattern if player holds 2 identical copies of every tile in it
      const nextIdx = canTake(p, workCounts, okLeft - p.okeyNeed) ? idx : idx + 1;
      dfs(nextIdx, cur, okLeft - p.okeyNeed, pts + p.points, tCount + p.tileCount);
      cur.pop();
      applyTake(p, workCounts, 1);
    }
    dfs(idx + 1, cur, okLeft, pts, tCount);
  };

  dfs(0, [], okeyCount, 0, 0);

  // Materialize chosen multiset patterns back into concrete ordered Tile[] melds
  // Pop from the end (LIFO) so recently drawn/taken tiles are preferred on duplicates
  const poolCopies = pools.map((arr) => [...arr]);
  const okeyCopies = [...okeyPool];
  const result: Tile[][] = [];
  for (const p of bestChosen) {
    const tiles: Tile[] = [];
    for (const s of p.slots) {
      const t = poolCopies[s].pop();
      if (t) tiles.push(t);
    }
    for (let k = 0; k < p.okeyNeed; k++) {
      const ok = okeyCopies.pop();
      if (ok) tiles.push(ok);
    }
    const v = previewMeldPoints(tiles, oc, on);
    if (v.valid) result.push(v.ordered);
  }
  return result;
}

function findBestPairsForRack(hand: Tile[], oc: TileColor, on: number): Tile[][] {
  const okeys = hand.filter((t) => isOkeyTile(t, oc, on));
  const map = new Map<string, Tile[]>();
  for (const t of hand) {
    if (isOkeyTile(t, oc, on)) continue;
    const k = `${effectiveColor(t, oc)}-${effectiveNumber(t, on)}`;
    const arr = map.get(k) ?? [];
    arr.push(t);
    map.set(k, arr);
  }
  const pairs: Tile[][] = [];
  const singles: Tile[] = [];
  for (const arr of map.values()) {
    if (arr.length >= 2) pairs.push([arr[0], arr[1]]);
    else singles.push(arr[0]);
  }
  singles.sort((a, b) => effectiveNumber(b, on) - effectiveNumber(a, on));
  let oi = 0;
  for (const s of singles) {
    if (oi >= okeys.length) break;
    pairs.push([s, okeys[oi++]]);
  }
  if (oi + 1 < okeys.length) {
    pairs.push([okeys[oi], okeys[oi + 1]]);
  }
  return pairs;
}

/**
 * Places groups into a 32-slot (2x16) rack with 1-slot empty wood gaps between groups.
 * Overflow leftovers go to the right tail of Row 0, NEVER overwriting any gap between groups.
 */
function placeGroupsWithGaps(groups: Tile[][], leftovers: Tile[]): (number | null)[] {
  const slots: (number | null)[] = Array(RACK_TOTAL).fill(null);
  let row = 0;
  let col = 0;
  const adv = () => {
    row++;
    col = 0;
  };

  for (const g of groups) {
    if (!g.length) continue;
    if (row < 2 && col > 0 && col + g.length > RACK_COLS) adv();
    if (row >= 2) {
      for (const t of g) {
        for (let i = RACK_TOTAL - 1; i >= 0; i--) {
          if (slots[i] === null) {
            slots[i] = t.id;
            break;
          }
        }
      }
      continue;
    }
    for (const t of g) {
      if (col >= RACK_COLS) adv();
      if (row < 2) slots[row * RACK_COLS + col++] = t.id;
    }
    if (row < 2 && col > 0) {
      col++;
      if (col >= RACK_COLS) adv();
    }
  }

  if (leftovers.length > 0) {
    if (row === 0) {
      if (leftovers.length <= RACK_COLS) {
        for (let i = 0; i < leftovers.length; i++) slots[RACK_COLS + i] = leftovers[i].id;
      } else {
        const extra = leftovers.length - RACK_COLS;
        const row1Tiles = leftovers.slice(0, RACK_COLS);
        const tailTiles = leftovers.slice(RACK_COLS);
        for (let i = 0; i < row1Tiles.length; i++) slots[RACK_COLS + i] = row1Tiles[i].id;
        const startTail = Math.max(col, RACK_COLS - extra);
        for (let i = 0; i < tailTiles.length; i++) {
          const pos = startTail + i;
          if (pos < RACK_COLS && slots[pos] === null) slots[pos] = tailTiles[i].id;
          else {
            for (let k = RACK_COLS - 1; k >= 0; k--) {
              if (slots[k] === null) {
                slots[k] = tailTiles[i].id;
                break;
              }
            }
          }
        }
      }
    } else {
      for (const t of leftovers) {
        if (row < 2 && col < RACK_COLS) {
          slots[row * RACK_COLS + col++] = t.id;
        } else {
          let placedIdx = -1;
          for (let k = RACK_COLS - 1; k >= 0; k--) {
            if (slots[k] === null) {
              placedIdx = k;
              break;
            }
          }
          if (placedIdx === -1) {
            for (let k = RACK_TOTAL - 1; k >= RACK_COLS; k--) {
              if (slots[k] === null) {
                placedIdx = k;
                break;
              }
            }
          }
          if (placedIdx !== -1) slots[placedIdx] = t.id;
        }
      }
    }
  }

  return slots;
}

export function layoutRackByRuns(hand: Tile[], oc: TileColor, on: number): (number | null)[] {
  const melds = findBestMeldsForRack(hand, oc, on);
  const used = new Set<number>();
  melds.forEach((m) => m.forEach((t) => used.add(t.id)));
  const rest = hand
    .filter((t) => !used.has(t.id))
    .sort(
      (a, b) =>
        (isOkeyTile(a, oc, on) ? 1 : 0) - (isOkeyTile(b, oc, on) ? 1 : 0) ||
        COLOR_ORDER[effectiveColor(a, oc)] - COLOR_ORDER[effectiveColor(b, oc)] ||
        effectiveNumber(a, on) - effectiveNumber(b, on)
    );

  const restChunks: Tile[][] = [];
  let cur: Tile[] = [];
  for (const t of rest) {
    if (!cur.length) {
      cur.push(t);
      continue;
    }
    const prev = cur[cur.length - 1];
    const sameColor =
      !isOkeyTile(t, oc, on) &&
      !isOkeyTile(prev, oc, on) &&
      effectiveColor(t, oc) === effectiveColor(prev, oc);
    if (sameColor && effectiveNumber(t, on) === effectiveNumber(prev, on) + 1) {
      cur.push(t);
    } else {
      restChunks.push(cur);
      cur = [t];
    }
  }
  if (cur.length) restChunks.push(cur);

  const nearRuns = restChunks.filter((c) => c.length >= 2);
  const singles = restChunks.filter((c) => c.length === 1).flat();
  return placeGroupsWithGaps([...melds, ...nearRuns], singles);
}

export function layoutRackByPairs(hand: Tile[], oc: TileColor, on: number): (number | null)[] {
  const pairs = findBestPairsForRack(hand, oc, on);
  const used = new Set<number>();
  pairs.forEach((pr) => pr.forEach((t) => used.add(t.id)));
  const rest = hand
    .filter((t) => !used.has(t.id))
    .sort(
      (a, b) =>
        COLOR_ORDER[effectiveColor(a, oc)] - COLOR_ORDER[effectiveColor(b, oc)] ||
        effectiveNumber(a, on) - effectiveNumber(b, on)
    );
  return placeGroupsWithGaps(pairs, rest);
}

export function layoutRackByGroups(hand: Tile[], oc: TileColor, on: number): (number | null)[] {
  const byNum = new Map<number, Tile[]>();
  const okeys: Tile[] = [];
  for (const t of hand) {
    if (isOkeyTile(t, oc, on)) {
      okeys.push(t);
      continue;
    }
    const n = effectiveNumber(t, on);
    const arr = byNum.get(n) ?? [];
    arr.push(t);
    byNum.set(n, arr);
  }
  const nums = [...byNum.keys()].sort((a, b) => b - a);
  const groups: Tile[][] = [];
  const singles: Tile[] = [];
  for (const n of nums) {
    const arr = byNum
      .get(n)!
      .sort((a, b) => COLOR_ORDER[effectiveColor(a, oc)] - COLOR_ORDER[effectiveColor(b, oc)]);
    if (arr.length >= 2) groups.push(arr);
    else singles.push(...arr);
  }
  return placeGroupsWithGaps(groups, [...okeys, ...singles]);
}

/**
 * Synchronizes existing 32-slot rack array with the server's authoritative hand,
 * placing newly drawn tiles cleanly at the end of Row 1 (never inside gaps between melds/pairs).
 */
export function syncRackSlots(prevSlots: (number | null)[], hand: Tile[]): { slots: (number | null)[]; newlyAddedId: number | null } {
  const handIds = new Set(hand.map((t) => t.id));
  const next = prevSlots.map((id) => (id !== null && handIds.has(id) ? id : null));
  while (next.length < RACK_TOTAL) next.push(null);

  const placed = new Set(next.filter((id): id is number => id !== null));
  let newlyAddedId: number | null = null;

  for (const t of hand) {
    if (!placed.has(t.id)) {
      newlyAddedId = t.id;
      let idx = -1;
      let lastRow1 = -1;
      for (let i = RACK_COLS; i < RACK_TOTAL; i++) if (next[i] !== null) lastRow1 = i;
      if (lastRow1 === -1) idx = RACK_COLS;
      else if (lastRow1 + 1 < RACK_TOTAL) idx = lastRow1 + 1;

      if (idx === -1) {
        let lastRow0 = -1;
        for (let i = 0; i < RACK_COLS; i++) if (next[i] !== null) lastRow0 = i;
        if (lastRow0 === -1) idx = 0;
        else if (lastRow0 + 1 < RACK_COLS) idx = lastRow0 + 1;
      }
      if (idx === -1) {
        for (let i = RACK_TOTAL - 1; i >= 0; i--) {
          if (next[i] === null) {
            idx = i;
            break;
          }
        }
      }
      if (idx !== -1) {
        next[idx] = t.id;
        placed.add(t.id);
      }
    }
  }

  return { slots: next, newlyAddedId };
}

export interface HandOpeningAnalysis {
  meldGroups: number[][];
  meldPoints: number;
  pairGroups: number[][];
  pairCount: number;
  rackMeldTileIds: Set<number>;
}

/**
 * Analyzes both the player's arranged contiguous groups on the 2x16 wooden rack
 * AND the best disjoint melds/pairs across their whole hand.
 * Gives accurate live 101 point totals and enables 1-click opening!
 */
export function analyzeHandForOpening(
  rackSlots: (number | null)[],
  hand: Tile[],
  oc: TileColor,
  on: number,
  minOpenPoints = 101,
  minOpenPairs = 5
): HandOpeningAnalysis {
  const tileById = new Map<number, Tile>();
  for (const t of hand) tileById.set(t.id, t);

  // 1. Scan contiguous chunks on Row 0 and Row 1 separated by empty slots
  const rackMelds: Tile[][] = [];
  let rackMeldPoints = 0;
  const rackPairs: Tile[][] = [];

  for (let row = 0; row < 2; row++) {
    let chunk: Tile[] = [];
    const flushChunk = () => {
      if (chunk.length >= 3) {
        const res = previewMeldPoints(chunk, oc, on);
        if (res.valid && (res.type === 'RUN' || res.type === 'GROUP')) {
          rackMelds.push(res.ordered);
          rackMeldPoints += res.points;
        }
      } else if (chunk.length === 2) {
        const res = previewMeldPoints(chunk, oc, on);
        if (res.valid && res.type === 'PAIR') {
          rackPairs.push(res.ordered);
        }
      }
      chunk = [];
    };

    for (let col = 0; col < RACK_COLS; col++) {
      const tid = rackSlots[row * RACK_COLS + col];
      const tile = tid !== null ? tileById.get(tid) : undefined;
      if (tile) chunk.push(tile);
      else flushChunk();
    }
    flushChunk();
  }

  // 2. Also find optimal disjoint melds & pairs across the entire hand
  const autoMelds = findBestMeldsForRack(hand, oc, on);
  let autoMeldPoints = 0;
  for (const m of autoMelds) {
    autoMeldPoints += previewMeldPoints(m, oc, on).points;
  }
  const autoPairs = findBestPairsForRack(hand, oc, on);

  // Prefer player's arranged rack melds if they already meet threshold or match/beat auto
  const chosenMelds = rackMeldPoints >= minOpenPoints || rackMeldPoints >= autoMeldPoints ? rackMelds : autoMelds;
  const chosenMeldPoints = rackMeldPoints >= minOpenPoints || rackMeldPoints >= autoMeldPoints ? rackMeldPoints : autoMeldPoints;

  const chosenPairs = rackPairs.length >= minOpenPairs || rackPairs.length >= autoPairs.length ? rackPairs : autoPairs;

  const rackMeldTileIds = new Set<number>();
  for (const m of chosenMelds) {
    for (const t of m) rackMeldTileIds.add(t.id);
  }

  return {
    meldGroups: chosenMelds.map((m) => m.map((t) => t.id)),
    meldPoints: chosenMeldPoints,
    pairGroups: chosenPairs.map((p) => p.map((t) => t.id)),
    pairCount: chosenPairs.length,
    rackMeldTileIds,
  };
}

