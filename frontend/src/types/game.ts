export type TileColor = 'RED' | 'BLACK' | 'BLUE' | 'YELLOW';
export type MeldType = 'RUN' | 'GROUP' | 'PAIR';
export type TurnPhase = 'WAITING_FOR_PLAYERS' | 'DRAW' | 'PLAY_OR_DISCARD' | 'ROUND_OVER' | 'GAME_OVER';
export type BotDifficulty = 'EASY' | 'MEDIUM' | 'HARD';
export type FinishType =
  | 'NORMAL'
  | 'OKEY_DISCARD'
  | 'PAIR_FINISH'
  | 'ELDEN_FINISH'
  | 'ELDEN_OKEY_FINISH'
  | 'PAIR_OKEY_FINISH'
  | 'DECK_EMPTY';

export interface Tile {
  id: number;
  color: TileColor | null;
  number: number;
  fakeJoker: boolean;
}

export interface Meld {
  id: string;
  type: MeldType;
  tiles: Tile[];
  ownerSeat: number;
  pointValue: number;
}

export interface SeatPublicView {
  seat: number;
  username: string;
  avatar: string;
  bot: boolean;
  botDifficulty: BotDifficulty | null;
  connected: boolean;
  tileCount: number;
  opened: boolean;
  openedByPairs: boolean;
  openPoints: number;
  inRoundPenalty: number;
  roundPenalty: number;
  totalScore: number;
  lastDiscard: Tile | null;
  discardCount: number;
}

export interface PlayerRoundScore {
  seat: number;
  username: string;
  avatar: string;
  opened: boolean;
  openedByPairs: boolean;
  remainingTilesCount: number;
  roundPenalty: number;
  cumulativeScore: number;
  note: string;
}

export interface RoundSummary {
  roundNumber: number;
  winnerSeat: number;
  winnerUsername: string;
  finishType: FinishType;
  scores: PlayerRoundScore[];
}

export interface PlayerGameView {
  roomCode: string;
  roomName: string;
  privateRoom: boolean;
  katlamali: boolean;
  minOpenPoints: number;
  minOpenPairs: number;
  betAmount: number;
  maxRounds: number;
  roundNumber: number;
  turnNumber: number;
  viewerSeat: number;
  currentSeat: number;
  phase: TurnPhase;
  turnDeadlineMs: number;
  deckCount: number;
  indicatorTile: Tile | null;
  okeyColor: TileColor;
  okeyNumber: number;
  myHand: Tile[];
  mustOpenBecauseTookDiscard: boolean;
  takenDiscardTile: Tile | null;
  tableMelds: Meld[];
  players: SeatPublicView[];
  moveLog: string[];
  lastRoundSummary: RoundSummary | null;
  roundHistory: RoundSummary[];
}

export interface UserAccount {
  id: number;
  username: string;
  avatar: string;
  chips: number;
  wins: number;
  losses: number;
  gamesPlayed: number;
  bestScore: number;
  dailyRewardStreak: number;
  lastDailyClaimDate: string | null;
  tableTheme: 'blue' | 'emerald' | 'walnut' | 'midnight';
  tileTheme: 'ivory' | 'wood' | 'obsidian';
  soundEnabled: boolean;
  darkMode: boolean;
}

export interface RoomSummary {
  roomCode: string;
  roomName: string;
  privateRoom: boolean;
  katlamali: boolean;
  betAmount: number;
  maxRounds: number;
  humanCount: number;
  phase: TurnPhase;
}

export interface MatchHistoryItem {
  id: number;
  roomCode: string;
  winnerUsername: string;
  finishType: string;
  betAmount: number;
  participants: string;
  scoresSummary: string;
  playedAt: string;
}

export interface FriendshipItem {
  id: number;
  username: string;
  friendUsername: string;
  createdAt: string;
}

export interface ChatMessage {
  sender: string;
  avatar: string;
  text: string;
  timestampMs: number;
}

export const AVATAR_OPTIONS: { id: string; label: string; emoji: string }[] = [
  { id: 'crown', label: 'Kral', emoji: '👑' },
  { id: 'lion', label: 'Aslan', emoji: '🦁' },
  { id: 'fox', label: 'Tilki', emoji: '🦊' },
  { id: 'owl', label: 'Baykuş', emoji: '🦉' },
  { id: 'wolf', label: 'Kurt', emoji: '🐺' },
  { id: 'cat', label: 'Kedi', emoji: '🐱' },
  { id: 'diamond', label: 'Elmas', emoji: '💎' },
  { id: 'fire', label: 'Ateş', emoji: '🔥' },
];

export function getAvatarEmoji(id: string | undefined | null): string {
  return AVATAR_OPTIONS.find((a) => a.id === id)?.emoji ?? '👑';
}

export function isOkeyTile(tile: Tile, okeyColor: TileColor, okeyNumber: number): boolean {
  return !tile.fakeJoker && tile.color === okeyColor && tile.number === okeyNumber;
}
