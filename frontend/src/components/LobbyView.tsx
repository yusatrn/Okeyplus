import React, { useEffect, useState } from 'react';
import {
  Bot,
  Coins,
  DoorOpen,
  Gift,
  History,
  Moon,
  Play,
  PlusCircle,
  RefreshCw,
  Settings,
  Sun,
  Trophy,
  Users,
} from 'lucide-react';
import { api } from '../services/api';
import type { BotDifficulty, PlayerGameView, RoomSummary, UserAccount } from '../types/game';
import { getAvatarEmoji } from '../types/game';

interface LobbyViewProps {
  user: UserAccount;
  onEnterRoom: (view: PlayerGameView) => void;
  onOpenModal: (modal: 'daily' | 'leaderboard' | 'profile' | 'friends' | 'settings') => void;
  onToggleDarkMode: () => void;
  onNotify: (msg: string, type?: 'info' | 'success' | 'error') => void;
}

export const LobbyView: React.FC<LobbyViewProps> = ({
  user,
  onEnterRoom,
  onOpenModal,
  onToggleDarkMode,
  onNotify,
}) => {
  const [rooms, setRooms] = useState<RoomSummary[]>([]);
  const [loadingRooms, setLoadingRooms] = useState(false);

  // Quick Play state
  const [qpDiff, setQpDiff] = useState<BotDifficulty>('MEDIUM');
  const [qpBet, setQpBet] = useState(250);
  const [qpRounds, setQpRounds] = useState(3);
  const [qpKatlamali, setQpKatlamali] = useState(false);
  const [busy, setBusy] = useState(false);

  // Create Room state
  const [roomName, setRoomName] = useState('');
  const [privateRoom, setPrivateRoom] = useState(false);
  const [createBet, setCreateBet] = useState(250);
  const [createRounds, setCreateRounds] = useState(3);
  const [createDiff, setCreateDiff] = useState<BotDifficulty>('MEDIUM');
  const [autoStart, setAutoStart] = useState(true);
  const [createKatlamali, setCreateKatlamali] = useState(false);

  // Join by code
  const [joinCode, setJoinCode] = useState('');

  const fetchRooms = async () => {
    setLoadingRooms(true);
    try {
      const list = await api.listRooms();
      setRooms(list);
    } catch {
      // ignore
    } finally {
      setLoadingRooms(false);
    }
  };

  useEffect(() => {
    fetchRooms();
    const id = window.setInterval(fetchRooms, 8000);
    return () => clearInterval(id);
  }, []);

  const handleQuickPlay = async () => {
    setBusy(true);
    try {
      const view = await api.quickPlay(user.username, user.avatar, qpDiff, qpBet, qpRounds, qpKatlamali);
      onEnterRoom(view);
    } catch (e) {
      onNotify(e instanceof Error ? e.message : 'Masa başlatılamadı.', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleCreateRoom = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      const view = await api.createRoom({
        username: user.username,
        avatar: user.avatar,
        roomName: roomName.trim() || `${user.username}'in Masası`,
        privateRoom,
        betAmount: createBet,
        maxRounds: createRounds,
        botDifficulty: createDiff,
        autoStartWithBots: autoStart,
        katlamali: createKatlamali,
      });
      onEnterRoom(view);
    } catch (e) {
      onNotify(e instanceof Error ? e.message : 'Oda oluşturulamadı.', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleJoinCode = async (codeToJoin?: string) => {
    const code = (codeToJoin ?? joinCode).trim().toUpperCase();
    if (!code) {
      onNotify('Lütfen bir oda kodu girin.', 'error');
      return;
    }
    setBusy(true);
    try {
      const view = await api.joinRoom(code, user.username, user.avatar);
      onEnterRoom(view);
    } catch (e) {
      onNotify(e instanceof Error ? e.message : 'Odaya katılınamadı.', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="lobby-shell">
      <header className="topbar">
        <div className="brand">
          <div className="brand-mark">101</div>
          <div>
            <h1>Okeyplus</h1>
            <div className="brand-sub">Klasik 101 Okey • Gerçek Zamanlı Çok Oyunculu</div>
          </div>
        </div>

        <div className="topbar-actions">
          <span className="badge-chip">
            <Coins size={15} /> {user.chips.toLocaleString('tr-TR')} Çip
          </span>
          <button id="btn-daily-reward" className="btn btn-sm btn-primary" onClick={() => onOpenModal('daily')}>
            <Gift size={15} /> Günlük Ödül
          </button>
          <button id="btn-leaderboard" className="btn btn-sm" onClick={() => onOpenModal('leaderboard')}>
            <Trophy size={15} /> Sıralama
          </button>
          <button id="btn-friends" className="btn btn-sm" onClick={() => onOpenModal('friends')}>
            <Users size={15} /> Arkadaşlar
          </button>
          <button id="btn-profile" className="btn btn-sm" onClick={() => onOpenModal('profile')}>
            <History size={15} /> {getAvatarEmoji(user.avatar)} {user.username}
          </button>
          <button id="btn-settings" className="btn btn-sm" onClick={() => onOpenModal('settings')}>
            <Settings size={15} />
          </button>
          <button id="btn-theme-toggle" className="btn btn-sm" onClick={onToggleDarkMode} title="Gece / Gündüz Teması">
            {user.darkMode ? <Sun size={15} /> : <Moon size={15} />}
          </button>
        </div>
      </header>

      <main className="lobby-main">
        {/* LEFT COLUMN */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
          <section className="panel panel-hero">
            <h2 style={{ fontSize: '1.5rem', display: 'flex', alignItems: 'center', gap: 10 }}>
              <Bot size={24} /> Hızlı 101 Okey Başlat
            </h2>
            <p>
              Beklemeden anında masaya otur. 106 taş, gösterge, sahte okey, 101 açılış, 5 çift açma, taş işleme ve stratejik yapay zekâ botları hazır.
            </p>

            <div className="form-grid" style={{ gridTemplateColumns: 'repeat(4, 1fr)' }}>
              <div className="form-field">
                <label htmlFor="qp-diff">Bot Seviyesi</label>
                <select id="qp-diff" className="select" value={qpDiff} onChange={(e) => setQpDiff(e.target.value as BotDifficulty)}>
                  <option value="EASY">Kolay</option>
                  <option value="MEDIUM">Orta</option>
                  <option value="HARD">Zor (Usta)</option>
                </select>
              </div>
              <div className="form-field">
                <label htmlFor="qp-mode">Oyun Modu</label>
                <select id="qp-mode" className="select" value={qpKatlamali ? 'katlamali' : 'katlamasiz'} onChange={(e) => setQpKatlamali(e.target.value === 'katlamali')}>
                  <option value="katlamasiz">Katlamasız</option>
                  <option value="katlamali">Katlamalı</option>
                </select>
              </div>
              <div className="form-field">
                <label htmlFor="qp-bet">Masa Bahsi</label>
                <select id="qp-bet" className="select" value={qpBet} onChange={(e) => setQpBet(Number(e.target.value))}>
                  <option value={100}>100 Çip</option>
                  <option value={250}>250 Çip</option>
                  <option value={500}>500 Çip</option>
                  <option value={1000}>1.000 Çip</option>
                </select>
              </div>
              <div className="form-field">
                <label htmlFor="qp-rounds">El Sayısı</label>
                <select id="qp-rounds" className="select" value={qpRounds} onChange={(e) => setQpRounds(Number(e.target.value))}>
                  <option value={1}>Tek El</option>
                  <option value={3}>3 El</option>
                  <option value={5}>5 El</option>
                </select>
              </div>
            </div>

            <button id="btn-quick-play" className="btn btn-primary" style={{ width: '100%', padding: '13px 18px', fontSize: '1rem' }} onClick={handleQuickPlay} disabled={busy}>
              <Play size={18} /> {busy ? 'Masa hazırlanıyor...' : 'Hemen 101 Okey Oyna'}
            </button>
          </section>

          <section className="panel">
            <h2 style={{ fontSize: '1.2rem', display: 'flex', alignItems: 'center', gap: 8, marginBottom: 14 }}>
              <PlusCircle size={20} /> Yeni Masa / Özel Oda Oluştur
            </h2>
            <form onSubmit={handleCreateRoom}>
              <div className="form-grid">
                <div className="form-field">
                  <label htmlFor="create-room-name">Masa Adı</label>
                  <input
                    id="create-room-name"
                    className="input"
                    placeholder="Örn: Akşam 101 Masası"
                    value={roomName}
                    onChange={(e) => setRoomName(e.target.value)}
                  />
                </div>
                <div className="form-field">
                  <label htmlFor="create-room-type">Oda Türü &amp; Mod</label>
                  <div style={{ display: 'flex', gap: 6 }}>
                    <select id="create-room-type" className="select" value={privateRoom ? 'private' : 'public'} onChange={(e) => setPrivateRoom(e.target.value === 'private')}>
                      <option value="public">Herkese Açık</option>
                      <option value="private">Özel (Kodla)</option>
                    </select>
                    <select id="create-katlamali" className="select" value={createKatlamali ? 'katlamali' : 'katlamasiz'} onChange={(e) => setCreateKatlamali(e.target.value === 'katlamali')}>
                      <option value="katlamasiz">Katlamasız</option>
                      <option value="katlamali">Katlamalı</option>
                    </select>
                  </div>
                </div>
                <div className="form-field">
                  <label htmlFor="create-bet">Bahis &amp; El</label>
                  <div style={{ display: 'flex', gap: 6 }}>
                    <select id="create-bet" className="select" value={createBet} onChange={(e) => setCreateBet(Number(e.target.value))}>
                      <option value={100}>100 Çip</option>
                      <option value={250}>250 Çip</option>
                      <option value={500}>500 Çip</option>
                      <option value={1000}>1.000 Çip</option>
                    </select>
                    <select className="select" value={createRounds} onChange={(e) => setCreateRounds(Number(e.target.value))}>
                      <option value={1}>1 El</option>
                      <option value={3}>3 El</option>
                      <option value={5}>5 El</option>
                    </select>
                  </div>
                </div>
                <div className="form-field">
                  <label htmlFor="create-start-mode">Başlatma &amp; Bot</label>
                  <div style={{ display: 'flex', gap: 6 }}>
                    <select id="create-start-mode" className="select" value={autoStart ? 'auto' : 'wait'} onChange={(e) => setAutoStart(e.target.value === 'auto')}>
                      <option value="auto">Hemen Başlat</option>
                      <option value="wait">Arkadaş Bekle</option>
                    </select>
                    <select className="select" value={createDiff} onChange={(e) => setCreateDiff(e.target.value as BotDifficulty)}>
                      <option value="EASY">Kolay</option>
                      <option value="MEDIUM">Orta</option>
                      <option value="HARD">Zor</option>
                    </select>
                  </div>
                </div>
              </div>
              <button id="btn-create-room" type="submit" className="btn btn-emerald" style={{ width: '100%' }} disabled={busy}>
                <PlusCircle size={17} /> Masa Oluştur ve Otur
              </button>
            </form>
          </section>
        </div>

        {/* RIGHT COLUMN */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
          <section className="panel">
            <h2 style={{ fontSize: '1.15rem', display: 'flex', alignItems: 'center', gap: 8 }}>
              <DoorOpen size={20} /> Özel Oda Koduyla Katıl
            </h2>
            <p style={{ margin: '6px 0 0', fontSize: '0.86rem', color: 'var(--text-secondary)' }}>
              Arkadaşından aldığın 6 haneli oda kodunu girerek aynı masaya katıl veya kopan oyununa yeniden bağlan.
            </p>
            <div className="join-code-row">
              <input
                id="input-join-code"
                className="input"
                placeholder="Örn: A7K9P2"
                value={joinCode}
                onChange={(e) => setJoinCode(e.target.value.toUpperCase())}
                maxLength={8}
              />
              <button id="btn-join-code" className="btn btn-primary" onClick={() => handleJoinCode()} disabled={busy}>
                Katıl
              </button>
            </div>
          </section>

          <section className="panel" style={{ flex: 1 }}>
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
              <h2 style={{ fontSize: '1.15rem' }}>Açık Online Masalar</h2>
              <button className="btn btn-sm" onClick={fetchRooms} disabled={loadingRooms}>
                <RefreshCw size={14} /> Yenile
              </button>
            </div>

            <div className="room-list">
              {rooms.map((r) => (
                <div key={r.roomCode} className="room-row">
                  <div>
                    <strong>{r.roomName}</strong>
                    <div className="room-meta">
                      <span>Kod: {r.roomCode}</span>
                      <span>• {r.katlamali ? 'Katlamalı' : 'Katlamasız'}</span>
                      <span>• {r.betAmount} Çip</span>
                      <span>• {r.humanCount}/4 Oyuncu</span>
                    </div>
                  </div>
                  <button className="btn btn-sm btn-emerald" onClick={() => handleJoinCode(r.roomCode)} disabled={busy}>
                    Katıl
                  </button>
                </div>
              ))}
              {rooms.length === 0 && (
                <div style={{ padding: '20px 10px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '0.88rem' }}>
                  Şu an açık online masa yok. Sol taraftan yeni bir masa oluşturabilir veya Hızlı Oyun başlatabilirsin!
                </div>
              )}
            </div>

            <div className="stats-strip">
              <div className="stat-box">
                <div className="stat-value" style={{ color: 'var(--accent-emerald-hover)' }}>{user.wins}</div>
                <div className="stat-label">Galibiyet</div>
              </div>
              <div className="stat-box">
                <div className="stat-value">{user.gamesPlayed}</div>
                <div className="stat-label">Toplam Maç</div>
              </div>
              <div className="stat-box">
                <div className="stat-value" style={{ color: 'var(--accent-gold)' }}>{user.dailyRewardStreak}g</div>
                <div className="stat-label">Günlük Seri</div>
              </div>
            </div>
          </section>
        </div>
      </main>
    </div>
  );
};
