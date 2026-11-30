import React, { useEffect, useState } from 'react';
import { Award, Copy, Gift, History, Moon, Settings, Sun, Trash2, Trophy, UserPlus, Users, Volume2, VolumeX, X } from 'lucide-react';
import { api } from '../services/api';
import type {
  FriendshipItem,
  MatchHistoryItem,
  RoundSummary,
  UserAccount,
} from '../types/game';
import { AVATAR_OPTIONS, getAvatarEmoji } from '../types/game';

/* ==================== DAILY REWARD MODAL ==================== */
export const DailyRewardModal: React.FC<{
  user: UserAccount;
  onClaimed: (updatedChips: number, streak: number) => void;
  onClose: () => void;
}> = ({ user, onClaimed, onClose }) => {
  const [status, setStatus] = useState<string>('');
  const [loading, setLoading] = useState(false);
  const rewards = [250, 400, 600, 850, 1100, 1500, 2500];

  const handleClaim = async () => {
    setLoading(true);
    try {
      const res = await api.claimDailyReward(user.username);
      setStatus(res.message);
      if (res.claimed) {
        onClaimed(res.chips, res.streak);
      }
    } catch (e) {
      setStatus(e instanceof Error ? e.message : 'Ödül alınamadı.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2><Gift size={20} /> Günlük Giriş Ödülleri</h2>
          <button className="btn btn-sm" onClick={onClose}><X size={16} /></button>
        </div>
        <p style={{ color: 'var(--text-secondary)', marginTop: 0, fontSize: '0.9rem' }}>
          Her gün giriş yaparak artan çip ödüllerini topla! Mevcut seri: <strong>{user.dailyRewardStreak} gün</strong>.
        </p>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: 8, marginBottom: 16 }}>
          {rewards.map((amt, i) => {
            const day = i + 1;
            const achieved = user.dailyRewardStreak >= day;
            return (
              <div
                key={day}
                style={{
                  padding: '10px 6px',
                  borderRadius: 10,
                  textAlign: 'center',
                  border: achieved ? '1px solid var(--accent-gold)' : '1px solid var(--border-subtle)',
                  background: achieved ? 'rgba(217, 160, 67, 0.16)' : 'var(--bg-surface-elevated)',
                }}
              >
                <div style={{ fontSize: '0.72rem', color: 'var(--text-muted)' }}>Gün {day}</div>
                <div style={{ fontWeight: 800, color: 'var(--accent-gold)', marginTop: 3 }}>+{amt}</div>
              </div>
            );
          })}
        </div>
        {status && (
          <div style={{ marginBottom: 12, fontWeight: 600, color: 'var(--accent-gold)', fontSize: '0.9rem' }}>
            {status}
          </div>
        )}
        <button id="claim-daily-btn" className="btn btn-primary" style={{ width: '100%' }} onClick={handleClaim} disabled={loading}>
          {loading ? 'Kontrol ediliyor...' : 'Bugünkü Ödülü Al'}
        </button>
      </div>
    </div>
  );
};

/* ==================== LEADERBOARD MODAL ==================== */
export const LeaderboardModal: React.FC<{ onClose: () => void }> = ({ onClose }) => {
  const [leaders, setLeaders] = useState<UserAccount[]>([]);

  useEffect(() => {
    api.getLeaderboard().then(setLeaders).catch(() => {});
  }, []);

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2><Trophy size={20} /> Liderlik Tablosu</h2>
          <button className="btn btn-sm" onClick={onClose}><X size={16} /></button>
        </div>
        <table className="score-table">
          <thead>
            <tr>
              <th>#</th>
              <th>Oyuncu</th>
              <th>Çip</th>
              <th>Galibiyet</th>
            </tr>
          </thead>
          <tbody>
            {leaders.map((u, i) => (
              <tr key={u.id}>
                <td><strong>{i + 1}</strong></td>
                <td>{getAvatarEmoji(u.avatar)} {u.username}</td>
                <td style={{ color: 'var(--accent-gold)', fontWeight: 700 }}>{u.chips.toLocaleString('tr-TR')}</td>
                <td>{u.wins} / {u.gamesPlayed}</td>
              </tr>
            ))}
            {leaders.length === 0 && (
              <tr><td colSpan={4} style={{ textAlign: 'center', color: 'var(--text-muted)' }}>Henüz kayıtlı oyuncu yok.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
};

/* ==================== PROFILE & HISTORY MODAL ==================== */
export const ProfileStatsModal: React.FC<{ user: UserAccount; onClose: () => void }> = ({ user, onClose }) => {
  const [history, setHistory] = useState<MatchHistoryItem[]>([]);

  useEffect(() => {
    api.getHistory(user.username).then(setHistory).catch(() => {});
  }, [user.username]);

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2><History size={20} /> {getAvatarEmoji(user.avatar)} {user.username} — İstatistikler</h2>
          <button className="btn btn-sm" onClick={onClose}><X size={16} /></button>
        </div>

        <div className="stats-strip" style={{ marginTop: 0, marginBottom: 16 }}>
          <div className="stat-box">
            <div className="stat-value" style={{ color: 'var(--accent-emerald-hover)' }}>{user.wins}</div>
            <div className="stat-label">Galibiyet</div>
          </div>
          <div className="stat-box">
            <div className="stat-value" style={{ color: '#e6636f' }}>{user.losses}</div>
            <div className="stat-label">Mağlubiyet</div>
          </div>
          <div className="stat-box">
            <div className="stat-value" style={{ color: 'var(--accent-gold)' }}>{user.bestScore}</div>
            <div className="stat-label">En İyi Skor</div>
          </div>
        </div>

        <h3 style={{ fontSize: '0.95rem', marginBottom: 8 }}>Son Oyun Geçmişi</h3>
        <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          {history.map((m) => (
            <div key={m.id} className="room-row" style={{ flexDirection: 'column', alignItems: 'flex-start', gap: 4 }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', width: '100%', fontSize: '0.86rem' }}>
                <strong>Kazanan: {m.winnerUsername}</strong>
                <span style={{ color: 'var(--accent-gold)' }}>{m.betAmount} Çip</span>
              </div>
              <div style={{ fontSize: '0.78rem', color: 'var(--text-secondary)' }}>{m.scoresSummary}</div>
            </div>
          ))}
          {history.length === 0 && (
            <div style={{ color: 'var(--text-muted)', fontSize: '0.86rem' }}>Henüz tamamlanmış maçınız bulunmuyor.</div>
          )}
        </div>
      </div>
    </div>
  );
};

/* ==================== FRIENDS MODAL ==================== */
export const FriendsModal: React.FC<{
  user: UserAccount;
  currentRoomCode?: string;
  onNotify: (msg: string) => void;
  onClose: () => void;
}> = ({ user, currentRoomCode, onNotify, onClose }) => {
  const [friends, setFriends] = useState<FriendshipItem[]>([]);
  const [newFriend, setNewFriend] = useState('');

  const load = () => api.getFriends(user.username).then(setFriends).catch(() => {});
  useEffect(() => {
    load();
  }, [user.username]);

  const handleAdd = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newFriend.trim()) return;
    try {
      await api.addFriend(user.username, newFriend.trim());
      setNewFriend('');
      load();
      onNotify('Arkadaş listesine eklendi!');
    } catch (err) {
      onNotify(err instanceof Error ? err.message : 'Eklenemedi.');
    }
  };

  const handleRemove = async (name: string) => {
    await api.removeFriend(user.username, name);
    load();
  };

  const handleInvite = (friendName: string) => {
    if (!currentRoomCode) {
      onNotify('Arkadaş davet etmek için önce bir masa oluşturun.');
      return;
    }
    const text = `Okeyplus 101 masama katıl! Oda Kodu: ${currentRoomCode}`;
    navigator.clipboard?.writeText(text).catch(() => {});
    onNotify(`${friendName} için davet kodu kopyalandı: ${currentRoomCode}`);
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2><Users size={20} /> Arkadaşlar</h2>
          <button className="btn btn-sm" onClick={onClose}><X size={16} /></button>
        </div>
        <form onSubmit={handleAdd} style={{ display: 'flex', gap: 8, marginBottom: 14 }}>
          <input
            className="input"
            placeholder="Arkadaş kullanıcı adı..."
            value={newFriend}
            onChange={(e) => setNewFriend(e.target.value)}
          />
          <button type="submit" className="btn btn-primary"><UserPlus size={16} /> Ekle</button>
        </form>

        <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          {friends.map((f) => (
            <div key={f.id} className="room-row">
              <strong>{f.friendUsername}</strong>
              <div style={{ display: 'flex', gap: 6 }}>
                <button className="btn btn-sm btn-emerald" onClick={() => handleInvite(f.friendUsername)}>
                  <Copy size={14} /> Davet Et
                </button>
                <button className="btn btn-sm" onClick={() => handleRemove(f.friendUsername)}>
                  <Trash2 size={14} />
                </button>
              </div>
            </div>
          ))}
          {friends.length === 0 && (
            <div style={{ color: 'var(--text-muted)', fontSize: '0.86rem' }}>Henüz arkadaş eklemediniz.</div>
          )}
        </div>
      </div>
    </div>
  );
};

/* ==================== SETTINGS MODAL ==================== */
export const SettingsModal: React.FC<{
  user: UserAccount;
  onUpdate: (patch: Partial<Pick<UserAccount, 'avatar' | 'tableTheme' | 'tileTheme' | 'soundEnabled' | 'darkMode'>>) => Promise<void>;
  onClose: () => void;
}> = ({ user, onUpdate, onClose }) => {
  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-card" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2><Settings size={20} /> Ayarlar &amp; Tasarım</h2>
          <button className="btn btn-sm" onClick={onClose}><X size={16} /></button>
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          <div className="form-field">
            <label>Masa Teması</label>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 8 }}>
              {[
                { id: 'blue', label: 'Klasik Mavi' },
                { id: 'emerald', label: 'Zümrüt Çuha' },
                { id: 'walnut', label: 'Ceviz Ahşap' },
              ].map((t) => (
                <button
                  key={t.id}
                  className={`btn btn-sm ${user.tableTheme === t.id ? 'btn-primary' : ''}`}
                  onClick={() => onUpdate({ tableTheme: t.id as UserAccount['tableTheme'] })}
                >
                  {t.label}
                </button>
              ))}
            </div>
          </div>

          <div className="form-field">
            <label>Taş Tasarımı</label>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 8 }}>
              {[
                { id: 'ivory', label: 'Klasik Fildişi' },
                { id: 'wood', label: 'Sıcak Ahşap' },
                { id: 'obsidian', label: 'Obsidyen Siyah' },
              ].map((t) => (
                <button
                  key={t.id}
                  className={`btn btn-sm ${user.tileTheme === t.id ? 'btn-primary' : ''}`}
                  onClick={() => onUpdate({ tileTheme: t.id as UserAccount['tileTheme'] })}
                >
                  {t.label}
                </button>
              ))}
            </div>
          </div>

          <div style={{ display: 'flex', gap: 10 }}>
            <button
              className={`btn ${user.soundEnabled ? 'btn-emerald' : ''}`}
              style={{ flex: 1 }}
              onClick={() => onUpdate({ soundEnabled: !user.soundEnabled })}
            >
              {user.soundEnabled ? <Volume2 size={16} /> : <VolumeX size={16} />}
              {user.soundEnabled ? 'Ses Efektleri Açık' : 'Ses Efektleri Kapalı'}
            </button>
            <button
              className="btn"
              style={{ flex: 1 }}
              onClick={() => onUpdate({ darkMode: !user.darkMode })}
            >
              {user.darkMode ? <Moon size={16} /> : <Sun size={16} />}
              {user.darkMode ? 'Gece Teması' : 'Gündüz Teması'}
            </button>
          </div>

          <div className="form-field">
            <label>Avatar</label>
            <div className="avatar-grid">
              {AVATAR_OPTIONS.map((opt) => (
                <button
                  key={opt.id}
                  type="button"
                  className={`avatar-option ${user.avatar === opt.id ? 'selected' : ''}`}
                  onClick={() => onUpdate({ avatar: opt.id })}
                >
                  <span className="avatar-emoji">{opt.emoji}</span>
                  <span style={{ fontSize: '0.72rem' }}>{opt.label}</span>
                </button>
              ))}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

const FINISH_TYPE_LABELS: Record<string, string> = {
  NORMAL: 'Normal Bitiş (-101)',
  OKEY_DISCARD: 'Okey Atarak Bitiş (-202 • 2x)',
  PAIR_FINISH: 'Çiftle Bitiş (-202 • 2x)',
  ELDEN_FINISH: 'Elden Bitiş (-202 • 2x)',
  ELDEN_OKEY_FINISH: 'Elden Okeyle Bitiş (-404 • 4x)',
  PAIR_OKEY_FINISH: 'Çift + Okeyle Bitiş (-404 • 4x)',
  DECK_EMPTY: 'Deste Bitti',
};

/* ==================== SCOREBOARD MODAL ==================== */
export const ScoreboardModal: React.FC<{
  summary: RoundSummary;
  isGameOver: boolean;
  maxRounds: number;
  onNextRound: () => void;
  onLeave: () => void;
}> = ({ summary, isGameOver, maxRounds, onNextRound, onLeave }) => {
  const sorted = [...summary.scores].sort((a, b) => a.cumulativeScore - b.cumulativeScore);

  return (
    <div className="modal-backdrop">
      <div className="modal-card" style={{ maxWidth: 580 }}>
        <div className="modal-header">
          <h2>
            <Award size={22} color="#d9a043" />
            {isGameOver ? 'Oyun Bitti — Final Puan Tablosu' : `El ${summary.roundNumber} / ${maxRounds} Sonucu`}
          </h2>
        </div>

        <div style={{ marginBottom: 14, padding: '10px 14px', borderRadius: 10, background: 'rgba(217, 160, 67, 0.14)', border: '1px solid rgba(217, 160, 67, 0.32)' }}>
          <strong>{summary.winnerUsername}</strong> bu eli kazandı! ({FINISH_TYPE_LABELS[summary.finishType] ?? summary.finishType})
        </div>

        <table className="score-table">
          <thead>
            <tr>
              <th>Oyuncu</th>
              <th>Durum / Not</th>
              <th>Bu El</th>
              <th>Toplam</th>
            </tr>
          </thead>
          <tbody>
            {sorted.map((s) => (
              <tr key={s.seat}>
                <td><strong>{getAvatarEmoji(s.avatar)} {s.username}</strong></td>
                <td style={{ fontSize: '0.8rem', color: 'var(--text-secondary)' }}>{s.note}</td>
                <td style={{ fontWeight: 700, color: s.roundPenalty < 0 ? '#2cb87b' : '#f26a75' }}>
                  {s.roundPenalty > 0 ? `+${s.roundPenalty}` : s.roundPenalty}
                </td>
                <td style={{ fontWeight: 800 }}>{s.cumulativeScore}</td>
              </tr>
            ))}
          </tbody>
        </table>

        <div style={{ display: 'flex', gap: 10, marginTop: 18 }}>
          {!isGameOver && (
            <button id="next-round-btn" className="btn btn-primary" style={{ flex: 1 }} onClick={onNextRound}>
              Sonraki Ele Geç
            </button>
          )}
          <button id="return-lobby-btn" className={`btn ${isGameOver ? 'btn-primary' : ''}`} style={{ flex: 1 }} onClick={onLeave}>
            Lobiye Dön
          </button>
        </div>
      </div>
    </div>
  );
};
