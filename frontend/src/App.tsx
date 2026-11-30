import React, { useCallback, useEffect, useState } from 'react';
import { api } from './services/api';
import { sound } from './services/sound';
import type { PlayerGameView, UserAccount } from './types/game';
import { AuthModal } from './components/AuthModal';
import { LobbyView } from './components/LobbyView';
import { GameTableView } from './components/GameTableView';
import {
  DailyRewardModal,
  FriendsModal,
  LeaderboardModal,
  ProfileStatsModal,
  SettingsModal,
} from './components/Modals';

interface Toast {
  id: number;
  message: string;
  type: 'info' | 'success' | 'error';
}

export const App: React.FC = () => {
  const [user, setUser] = useState<UserAccount | null>(null);
  const [activeGame, setActiveGame] = useState<PlayerGameView | null>(null);
  const [activeModal, setActiveModal] = useState<'daily' | 'leaderboard' | 'profile' | 'friends' | 'settings' | null>(null);
  const [toasts, setToasts] = useState<Toast[]>([]);

  const notify = useCallback((message: string, type: 'info' | 'success' | 'error' = 'info') => {
    const id = Date.now() + Math.random();
    setToasts((prev) => [...prev, { id, message, type }]);
    window.setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 3600);
  }, []);

  // Restore saved session if present
  useEffect(() => {
    const savedUsername = localStorage.getItem('okeyplus_username');
    if (savedUsername) {
      api
        .getProfile(savedUsername)
        .then(setUser)
        .catch(() => localStorage.removeItem('okeyplus_username'));
    }
  }, []);

  // Apply user theme and sound preferences to root element
  useEffect(() => {
    const root = document.documentElement;
    root.setAttribute('data-mode', user?.darkMode === false ? 'light' : 'dark');
    root.setAttribute('data-table-theme', user?.tableTheme ?? 'emerald');
    root.setAttribute('data-tile-theme', user?.tileTheme ?? 'ivory');
    sound.enabled = user?.soundEnabled ?? true;
  }, [user]);

  const handleLogin = async (username: string, avatar: string) => {
    const account = await api.login(username, avatar);
    localStorage.setItem('okeyplus_username', account.username);
    setUser(account);
    notify(`Hoş geldin, ${account.username}!`, 'success');
  };

  const refreshUser = useCallback(() => {
    if (!user) return;
    api.getProfile(user.username).then(setUser).catch(() => {});
  }, [user]);

  const handleUpdateSettings = async (
    patch: Partial<Pick<UserAccount, 'avatar' | 'tableTheme' | 'tileTheme' | 'soundEnabled' | 'darkMode'>>
  ) => {
    if (!user) return;
    const updated = await api.updateSettings(user.username, patch);
    setUser(updated);
  };

  return (
    <>
      {!user ? (
        <AuthModal onLogin={handleLogin} />
      ) : activeGame ? (
        <GameTableView
          initialState={activeGame}
          user={user}
          onLeave={() => {
            setActiveGame(null);
            refreshUser();
          }}
          onOpenSettings={() => setActiveModal('settings')}
          onOpenFriends={() => setActiveModal('friends')}
          onNotify={notify}
          onRefreshUser={refreshUser}
        />
      ) : (
        <LobbyView
          user={user}
          onEnterRoom={(view) => setActiveGame(view)}
          onOpenModal={(m) => setActiveModal(m)}
          onToggleDarkMode={() => handleUpdateSettings({ darkMode: !user.darkMode })}
          onNotify={notify}
        />
      )}

      {/* Global Modals */}
      {user && activeModal === 'daily' && (
        <DailyRewardModal
          user={user}
          onClaimed={(chips, streak) => setUser({ ...user, chips, dailyRewardStreak: streak })}
          onClose={() => setActiveModal(null)}
        />
      )}
      {activeModal === 'leaderboard' && <LeaderboardModal onClose={() => setActiveModal(null)} />}
      {user && activeModal === 'profile' && (
        <ProfileStatsModal user={user} onClose={() => setActiveModal(null)} />
      )}
      {user && activeModal === 'friends' && (
        <FriendsModal
          user={user}
          currentRoomCode={activeGame?.roomCode}
          onNotify={(m) => notify(m, 'success')}
          onClose={() => setActiveModal(null)}
        />
      )}
      {user && activeModal === 'settings' && (
        <SettingsModal
          user={user}
          onUpdate={handleUpdateSettings}
          onClose={() => setActiveModal(null)}
        />
      )}

      {/* Toasts */}
      <div className="toast-container">
        {toasts.map((t) => (
          <div key={t.id} className={`toast toast-${t.type}`}>
            {t.message}
          </div>
        ))}
      </div>
    </>
  );
};

export default App;
