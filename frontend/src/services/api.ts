import type {
  BotDifficulty,
  FriendshipItem,
  MatchHistoryItem,
  PlayerGameView,
  RoomSummary,
  UserAccount,
} from '../types/game';

async function request<T>(url: string, options?: RequestInit): Promise<T> {
  const res = await fetch(url, {
    headers: { 'Content-Type': 'application/json', ...(options?.headers ?? {}) },
    ...options,
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || data.message || `İstek başarısız (${res.status})`);
  }
  return data as T;
}

export const api = {
  login: (username: string, avatar: string) =>
    request<UserAccount>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({ username, avatar }),
    }),

  getProfile: (username: string) =>
    request<UserAccount>(`/api/users/${encodeURIComponent(username)}`),

  updateSettings: (
    username: string,
    settings: Partial<Pick<UserAccount, 'avatar' | 'tableTheme' | 'tileTheme' | 'soundEnabled' | 'darkMode'>>
  ) =>
    request<UserAccount>(`/api/users/${encodeURIComponent(username)}/settings`, {
      method: 'PUT',
      body: JSON.stringify(settings),
    }),

  claimDailyReward: (username: string) =>
    request<{ claimed: boolean; reward?: number; streak: number; chips: number; message: string }>(
      `/api/users/${encodeURIComponent(username)}/daily-reward`,
      { method: 'POST' }
    ),

  getLeaderboard: () => request<UserAccount[]>('/api/leaderboard'),

  getHistory: (username: string) =>
    request<MatchHistoryItem[]>(`/api/users/${encodeURIComponent(username)}/history`),

  getFriends: (username: string) =>
    request<FriendshipItem[]>(`/api/users/${encodeURIComponent(username)}/friends`),

  addFriend: (username: string, friendUsername: string) =>
    request<FriendshipItem>(`/api/users/${encodeURIComponent(username)}/friends`, {
      method: 'POST',
      body: JSON.stringify({ friendUsername }),
    }),

  removeFriend: (username: string, friendUsername: string) =>
    request<{ removed: boolean }>(
      `/api/users/${encodeURIComponent(username)}/friends/${encodeURIComponent(friendUsername)}`,
      { method: 'DELETE' }
    ),

  listRooms: () => request<RoomSummary[]>('/api/rooms'),

  quickPlay: (
    username: string,
    avatar: string,
    difficulty: BotDifficulty,
    betAmount: number,
    maxRounds: number,
    katlamali = false
  ) =>
    request<PlayerGameView>('/api/rooms/quick-play', {
      method: 'POST',
      body: JSON.stringify({ username, avatar, difficulty, betAmount, maxRounds, katlamali }),
    }),

  createRoom: (params: {
    username: string;
    avatar: string;
    roomName: string;
    privateRoom: boolean;
    betAmount: number;
    maxRounds: number;
    botDifficulty: BotDifficulty;
    autoStartWithBots: boolean;
    katlamali: boolean;
  }) =>
    request<PlayerGameView>('/api/rooms/create', {
      method: 'POST',
      body: JSON.stringify(params),
    }),

  joinRoom: (code: string, username: string, avatar: string) =>
    request<PlayerGameView>(`/api/rooms/${encodeURIComponent(code.trim().toUpperCase())}/join`, {
      method: 'POST',
      body: JSON.stringify({ username, avatar }),
    }),

  startRoom: (code: string) =>
    request<PlayerGameView>(`/api/rooms/${encodeURIComponent(code)}/start`, {
      method: 'POST',
    }),
};
