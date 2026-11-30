import type { Tile, TileColor } from '../types/game';
import { isOkeyTile } from '../types/game';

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
 * Sorts hand by color then ascending number (great for spotting Runs / Seri Per).
 */
export function sortHandByRuns(hand: Tile[], okeyColor: TileColor, okeyNumber: number): Tile[] {
  return [...hand].sort((a, b) => {
    const aOkey = isOkeyTile(a, okeyColor, okeyNumber) ? 1 : 0;
    const bOkey = isOkeyTile(b, okeyColor, okeyNumber) ? 1 : 0;
    if (aOkey !== bOkey) return aOkey - bOkey;
    const ca = COLOR_ORDER[effectiveColor(a, okeyColor)];
    const cb = COLOR_ORDER[effectiveColor(b, okeyColor)];
    if (ca !== cb) return ca - cb;
    return effectiveNumber(a, okeyNumber) - effectiveNumber(b, okeyNumber);
  });
}

/**
 * Sorts hand by number descending then color (great for spotting Groups / Grup Per & high-value 101 melds).
 */
export function sortHandByGroups(hand: Tile[], okeyColor: TileColor, okeyNumber: number): Tile[] {
  return [...hand].sort((a, b) => {
    const aOkey = isOkeyTile(a, okeyColor, okeyNumber) ? 1 : 0;
    const bOkey = isOkeyTile(b, okeyColor, okeyNumber) ? 1 : 0;
    if (aOkey !== bOkey) return aOkey - bOkey;
    const na = effectiveNumber(a, okeyNumber);
    const nb = effectiveNumber(b, okeyNumber);
    if (na !== nb) return nb - na;
    return COLOR_ORDER[effectiveColor(a, okeyColor)] - COLOR_ORDER[effectiveColor(b, okeyColor)];
  });
}

/**
 * Sorts hand putting identical pairs side-by-side (great for Çift Açma).
 */
export function sortHandByPairs(hand: Tile[], okeyColor: TileColor, okeyNumber: number): Tile[] {
  const counts = new Map<string, number>();
  for (const t of hand) {
    if (isOkeyTile(t, okeyColor, okeyNumber)) continue;
    const key = `${effectiveColor(t, okeyColor)}-${effectiveNumber(t, okeyNumber)}`;
    counts.set(key, (counts.get(key) ?? 0) + 1);
  }
  return [...hand].sort((a, b) => {
    const aOkey = isOkeyTile(a, okeyColor, okeyNumber) ? 1 : 0;
    const bOkey = isOkeyTile(b, okeyColor, okeyNumber) ? 1 : 0;
    if (aOkey !== bOkey) return bOkey - aOkey; // Okeys first for easy pairing
    const ka = `${effectiveColor(a, okeyColor)}-${effectiveNumber(a, okeyNumber)}`;
    const kb = `${effectiveColor(b, okeyColor)}-${effectiveNumber(b, okeyNumber)}`;
    const ca = (counts.get(ka) ?? 0) >= 2 ? 1 : 0;
    const cb = (counts.get(kb) ?? 0) >= 2 ? 1 : 0;
    if (ca !== cb) return cb - ca;
    if (ka !== kb) return ka.localeCompare(kb);
    return a.id - b.id;
  });
}

/**
 * Quick client-side meld point estimator for live UI preview (server remains authoritative).
 */
export function previewMeldPoints(tiles: Tile[], okeyColor: TileColor, okeyNumber: number): { valid: boolean; type: 'RUN' | 'GROUP' | 'PAIR' | null; points: number } {
  if (tiles.length === 2) {
    const [a, b] = tiles;
    const aO = isOkeyTile(a, okeyColor, okeyNumber);
    const bO = isOkeyTile(b, okeyColor, okeyNumber);
    if (aO && bO) return { valid: true, type: 'PAIR', points: okeyNumber * 2 };
    if (aO) return { valid: true, type: 'PAIR', points: effectiveNumber(b, okeyNumber) * 2 };
    if (bO) return { valid: true, type: 'PAIR', points: effectiveNumber(a, okeyNumber) * 2 };
    if (effectiveColor(a, okeyColor) === effectiveColor(b, okeyColor) && effectiveNumber(a, okeyNumber) === effectiveNumber(b, okeyNumber)) {
      return { valid: true, type: 'PAIR', points: effectiveNumber(a, okeyNumber) * 2 };
    }
    return { valid: false, type: null, points: 0 };
  }

  if (tiles.length < 3) return { valid: false, type: null, points: 0 };

  const okeys = tiles.filter((t) => isOkeyTile(t, okeyColor, okeyNumber));
  const regs = tiles.filter((t) => !isOkeyTile(t, okeyColor, okeyNumber));
  if (regs.length === 0) return { valid: false, type: null, points: 0 };

  let best: { valid: boolean; type: 'RUN' | 'GROUP' | null; points: number } = { valid: false, type: null, points: 0 };

  // Check GROUP
  if (tiles.length <= 4) {
    const num = effectiveNumber(regs[0], okeyNumber);
    const colors = new Set(regs.map((t) => effectiveColor(t, okeyColor)));
    if (regs.every((t) => effectiveNumber(t, okeyNumber) === num) && colors.size === regs.length) {
      best = { valid: true, type: 'GROUP', points: num * tiles.length };
    }
  }

  // Check RUN
  const runColor = effectiveColor(regs[0], okeyColor);
  const regNums = new Set(regs.map((t) => effectiveNumber(t, okeyNumber)));
  if (regs.every((t) => effectiveColor(t, okeyColor) === runColor) && regNums.size === regs.length) {
    const len = tiles.length;
    const trySeq = (seq: number[]) => {
      for (const n of regNums) {
        if (!seq.includes(n)) return;
      }
      if (seq.length - regNums.size === okeys.length) {
        const pts = seq.reduce((acc, n) => acc + n, 0);
        if (!best.valid || pts > best.points) {
          best = { valid: true, type: 'RUN', points: pts };
        }
      }
    };
    for (let s = 1; s + len - 1 <= 13; s++) {
      trySeq(Array.from({ length: len }, (_, i) => s + i));
    }
    if (len <= 13 && 15 - len >= 2) {
      const start = 15 - len;
      const seq = Array.from({ length: 13 - start + 1 }, (_, i) => start + i);
      seq.push(1);
      trySeq(seq);
    }
  }

  return best;
}
