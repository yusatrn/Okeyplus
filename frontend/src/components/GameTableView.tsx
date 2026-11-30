import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowDownToLine,
  ArrowUpFromLine,
  CheckCircle2,
  Clock,
  Copy,
  Layers,
  LogOut,
  MessageSquare,
  Play,
  Plus,
  RotateCcw,
  Send,
  Settings,
  Sparkles,
  Trash2,
  Users,
  Wifi,
  WifiOff,
  X,
} from 'lucide-react';
import { GameSocketClient } from '../services/ws';
import { sound } from '../services/sound';
import type { ChatMessage, PlayerGameView, Tile, UserAccount } from '../types/game';
import { getAvatarEmoji } from '../types/game';
import {
  previewMeldPoints,
  sortHandByGroups,
  sortHandByPairs,
  sortHandByRuns,
} from '../utils/meldHelper';
import { TileView } from './TileView';
import { ScoreboardModal } from './Modals';

interface GameTableViewProps {
  initialState: PlayerGameView;
  user: UserAccount;
  onLeave: () => void;
  onOpenSettings: () => void;
  onOpenFriends: () => void;
  onNotify: (msg: string, type?: 'info' | 'success' | 'error') => void;
  onRefreshUser: () => void;
}

const QUICK_MESSAGES = [
  'İyi oyunlar!',
  'Tebrikler!',
  'Güzel hamle!',
  'Hızlı oynayalım',
  'Eyvah 202!',
];

function colorTr(c: string): string {
  switch (c) {
    case 'RED': return 'Kırmızı';
    case 'BLACK': return 'Siyah';
    case 'BLUE': return 'Mavi';
    case 'YELLOW': return 'Sarı';
    default: return '';
  }
}

export const GameTableView: React.FC<GameTableViewProps> = ({
  initialState,
  user,
  onLeave,
  onOpenSettings,
  onOpenFriends,
  onNotify,
  onRefreshUser,
}) => {
  const [game, setGame] = useState<PlayerGameView>(initialState);
  const [connected, setConnected] = useState(false);
  const [rackOrder, setRackOrder] = useState<number[]>(() => initialState.myHand.map((t) => t.id));
  const [selectedIds, setSelectedIds] = useState<number[]>([]);
  const [stagedGroups, setStagedGroups] = useState<number[][]>([]);
  const [swapOkeyMode, setSwapOkeyMode] = useState(false);
  const [dragTileId, setDragTileId] = useState<number | null>(null);

  // Chat state
  const [chatOpen, setChatOpen] = useState(false);
  const [chatMessages, setChatMessages] = useState<ChatMessage[]>([]);
  const [chatInput, setChatInput] = useState('');
  const [unreadChat, setUnreadChat] = useState(0);

  // Live countdown timer
  const [secondsLeft, setSecondsLeft] = useState(45);

  const socketRef = useRef<GameSocketClient | null>(null);
  const prevPhaseRef = useRef(initialState.phase);

  // Connect WebSocket
  useEffect(() => {
    const client = new GameSocketClient(
      (ev) => {
        if (ev.type === 'GAME_STATE') {
          setGame(ev.state);
          if (ev.state.phase === 'ROUND_OVER' || ev.state.phase === 'GAME_OVER') {
            if (prevPhaseRef.current !== ev.state.phase) {
              sound.playOpenHand();
              onRefreshUser();
            }
          }
          prevPhaseRef.current = ev.state.phase;
        } else if (ev.type === 'CHAT_HISTORY') {
          setChatMessages(ev.messages);
        } else if (ev.type === 'CHAT_MESSAGE') {
          setChatMessages((prev) => [...prev, ev.message]);
          setChatOpen((open) => {
            if (!open) setUnreadChat((n) => n + 1);
            return open;
          });
        } else if (ev.type === 'ERROR') {
          sound.playError();
          onNotify(ev.message, 'error');
        }
      },
      (isConn) => setConnected(isConn)
    );

    socketRef.current = client;
    client.connect(initialState.roomCode, user.username, user.avatar);

    return () => {
      client.disconnect();
      socketRef.current = null;
    };
  }, [initialState.roomCode, user.username, user.avatar]);

  // Synchronize rackOrder whenever server hand changes
  useEffect(() => {
    const handIds = new Set(game.myHand.map((t) => t.id));
    setRackOrder((prev) => {
      const kept = prev.filter((id) => handIds.has(id));
      const keptSet = new Set(kept);
      const added = game.myHand.map((t) => t.id).filter((id) => !keptSet.has(id));
      return [...kept, ...added];
    });
    setSelectedIds((prev) => prev.filter((id) => handIds.has(id)));
    setStagedGroups((prev) =>
      prev.map((g) => g.filter((id) => handIds.has(id))).filter((g) => g.length > 0)
    );
  }, [game.myHand]);

  // Countdown timer tick
  useEffect(() => {
    const update = () => {
      const rem = Math.max(0, Math.ceil((game.turnDeadlineMs - Date.now()) / 1000));
      setSecondsLeft(rem);
    };
    update();
    const id = window.setInterval(update, 500);
    return () => clearInterval(id);
  }, [game.turnDeadlineMs]);

  const tileById = useMemo(() => {
    const map = new Map<number, Tile>();
    for (const t of game.myHand) map.set(t.id, t);
    return map;
  }, [game.myHand]);

  const orderedHand = useMemo(
    () => rackOrder.map((id) => tileById.get(id)).filter((t): t is Tile => Boolean(t)),
    [rackOrder, tileById]
  );

  const stagedIdSet = useMemo(() => {
    const set = new Set<number>();
    stagedGroups.forEach((g) => g.forEach((id) => set.add(id)));
    return set;
  }, [stagedGroups]);

  const mySeat = game.viewerSeat;
  const me = game.players[mySeat];
  const isMyTurn = game.currentSeat === mySeat && (game.phase === 'DRAW' || game.phase === 'PLAY_OR_DISCARD');
  const prevSeat = (mySeat + 3) % 4;
  const prevPlayer = game.players[prevSeat];

  // Opponents in clockwise order starting from my left: (mySeat+1), (mySeat+2), (mySeat+3)
  const opponents = [
    game.players[(mySeat + 1) % 4],
    game.players[(mySeat + 2) % 4],
    game.players[(mySeat + 3) % 4],
  ].filter(Boolean);

  // Live preview of currently selected tiles
  const selectedTiles = selectedIds.map((id) => tileById.get(id)).filter((t): t is Tile => Boolean(t));
  const selectedPreview = useMemo(
    () => previewMeldPoints(selectedTiles, game.okeyColor, game.okeyNumber),
    [selectedTiles, game.okeyColor, game.okeyNumber]
  );

  // Live summary of staged melds/pairs
  const stagedSummary = useMemo(() => {
    let totalPoints = 0;
    let pairCount = 0;
    let meldCount = 0;
    const details = stagedGroups.map((ids) => {
      const tiles = ids.map((id) => tileById.get(id)).filter((t): t is Tile => Boolean(t));
      const p = previewMeldPoints(tiles, game.okeyColor, game.okeyNumber);
      if (p.valid && p.type === 'PAIR') pairCount++;
      if (p.valid && (p.type === 'RUN' || p.type === 'GROUP')) {
        meldCount++;
        totalPoints += p.points;
      }
      return { ids, tiles, preview: p };
    });
    return { totalPoints, pairCount, meldCount, details };
  }, [stagedGroups, tileById, game.okeyColor, game.okeyNumber]);

  const sendAction = (payload: Record<string, unknown>) => {
    socketRef.current?.send(payload);
  };

  // ==================== HANDLERS ====================
  const toggleSelect = (id: number) => {
    if (stagedIdSet.has(id)) return;
    sound.playTileClick();
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  const handleDragStart = (id: number) => {
    setDragTileId(id);
  };

  const handleDropOnTile = (targetId: number) => {
    if (dragTileId === null || dragTileId === targetId) return;
    setRackOrder((prev) => {
      const next = prev.filter((x) => x !== dragTileId);
      const targetIdx = next.indexOf(targetId);
      if (targetIdx === -1) return prev;
      next.splice(targetIdx, 0, dragTileId);
      return next;
    });
    setDragTileId(null);
    sound.playTileClick();
  };

  const handleSort = (mode: 'runs' | 'groups' | 'pairs') => {
    sound.playTileClick();
    const sorted =
      mode === 'runs'
        ? sortHandByRuns(game.myHand, game.okeyColor, game.okeyNumber)
        : mode === 'groups'
          ? sortHandByGroups(game.myHand, game.okeyColor, game.okeyNumber)
          : sortHandByPairs(game.myHand, game.okeyColor, game.okeyNumber);
    setRackOrder(sorted.map((t) => t.id));
  };

  const handleStageSelected = () => {
    if (!selectedPreview.valid) {
      sound.playError();
      onNotify('Seçili taşlar geçerli bir Seri, Grup veya Çift oluşturmuyor.', 'error');
      return;
    }
    sound.playTileClick();
    setStagedGroups((prev) => [...prev, selectedIds]);
    setSelectedIds([]);
  };

  const handleOpenMelds = () => {
    const groups = stagedGroups.length > 0 ? stagedGroups : selectedIds.length >= 3 ? [selectedIds] : [];
    if (groups.length === 0) {
      onNotify('Önce per oluşturup ekleyin veya taşlarınızı seçin.', 'info');
      return;
    }
    sound.playOpenHand();
    sendAction({ type: 'OPEN_MELDS', groups });
    setStagedGroups([]);
    setSelectedIds([]);
  };

  const handleOpenPairs = () => {
    const groups = stagedGroups.length > 0 ? stagedGroups : selectedIds.length === 2 ? [selectedIds] : [];
    if (groups.length === 0) {
      onNotify('Çift açmak için en az 5 çift seçip Per Ekle ile ekleyin.', 'info');
      return;
    }
    sound.playOpenHand();
    sendAction({ type: 'OPEN_PAIRS', groups });
    setStagedGroups([]);
    setSelectedIds([]);
  };

  const handleDiscardSelected = () => {
    if (selectedIds.length !== 1) {
      onNotify('Atmak için ıstakanızdan tam olarak 1 taş seçin.', 'info');
      return;
    }
    sound.playDiscard();
    sendAction({ type: 'DISCARD', tileId: selectedIds[0] });
    setSelectedIds([]);
  };

  const handleTableMeldClick = (meldId: string) => {
    if (!isMyTurn || game.phase !== 'PLAY_OR_DISCARD' || !me?.opened) return;
    if (selectedIds.length !== 1) {
      onNotify('Taş işlemek veya okey almak için ıstakanızdan 1 taş seçin.', 'info');
      return;
    }
    sound.playTileClick();
    if (swapOkeyMode) {
      sendAction({ type: 'SWAP_OKEY', tileId: selectedIds[0], meldId });
      setSwapOkeyMode(false);
    } else {
      sendAction({ type: 'LAY_OFF', tileId: selectedIds[0], meldId });
    }
    setSelectedIds([]);
  };

  const handleCopyCode = () => {
    navigator.clipboard?.writeText(game.roomCode).catch(() => {});
    onNotify(`Oda kodu kopyalandı: ${game.roomCode}`, 'success');
  };

  const handleSendChat = (text: string) => {
    const trimmed = text.trim();
    if (!trimmed) return;
    sendAction({ type: 'CHAT', text: trimmed });
    setChatInput('');
  };

  // Split 2-row wooden rack evenly
  const splitIndex = Math.max(11, Math.ceil(orderedHand.length / 2));
  const topRow = orderedHand.slice(0, splitIndex);
  const bottomRow = orderedHand.slice(splitIndex);

  return (
    <div className="table-shell">
      {/* TOP BAR */}
      <header className="table-topbar">
        <div className="table-room-info">
          <strong style={{ fontFamily: 'var(--font-display)', fontSize: '1.05rem' }}>{game.roomName}</strong>
          <button className="room-code-pill" onClick={handleCopyCode} title="Oda kodunu kopyala">
            <Copy size={13} /> Kod: {game.roomCode}
          </button>
          <span style={{ fontSize: '0.82rem', color: 'rgba(247,243,235,0.75)' }}>
            El {Math.max(1, game.roundNumber)} / {game.maxRounds} • Bahis: {game.betAmount} Çip
          </span>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4, fontSize: '0.78rem', color: connected ? '#39d48d' : '#f26a75' }}>
            {connected ? <Wifi size={14} /> : <WifiOff size={14} />}
            {connected ? 'Canlı' : 'Bağlanıyor...'}
          </span>
        </div>

        <div className="action-group">
          <button className="btn btn-sm" onClick={onOpenFriends}>
            <Users size={14} /> Davet
          </button>
          <button
            className="btn btn-sm"
            onClick={() => {
              setChatOpen((o) => !o);
              setUnreadChat(0);
            }}
          >
            <MessageSquare size={14} /> Sohbet {unreadChat > 0 ? `(${unreadChat})` : ''}
          </button>
          <button className="btn btn-sm" onClick={onOpenSettings}>
            <Settings size={14} />
          </button>
          <button id="btn-leave-table" className="btn btn-sm btn-danger" onClick={onLeave}>
            <LogOut size={14} /> Masadan Kalk
          </button>
        </div>
      </header>

      {/* WAITING FOR PLAYERS BANNER */}
      {game.phase === 'WAITING_FOR_PLAYERS' && (
        <div style={{ maxWidth: 640, margin: '28px auto', padding: '22px', borderRadius: 16, background: 'rgba(14,11,8,0.78)', border: '1px solid rgba(217,160,67,0.4)', textAlign: 'center' }}>
          <h2>Oyuncular Bekleniyor</h2>
          <p style={{ color: 'rgba(247,243,235,0.8)', fontSize: '0.92rem' }}>
            Arkadaşların <strong>{game.roomCode}</strong> koduyla masaya katılabilir. İstediğin an boş koltukları botlarla doldurup oyunu başlatabilirsin.
          </p>
          <div style={{ display: 'flex', gap: 10, justifyContent: 'center', marginTop: 14 }}>
            <button className="btn" onClick={handleCopyCode}><Copy size={15} /> Kodu Kopyala</button>
            <button id="btn-start-waiting" className="btn btn-primary" onClick={() => sendAction({ type: 'NEXT_ROUND' })}>
              <Play size={16} /> Oyunu Şimdi Başlat
            </button>
          </div>
        </div>
      )}

      {/* OPPONENTS BAR */}
      <section className="opponents-bar">
        {opponents.map((opp) => {
          const active = game.currentSeat === opp.seat && (game.phase === 'DRAW' || game.phase === 'PLAY_OR_DISCARD');
          return (
            <div key={opp.seat} className={`opponent-card ${active ? 'active-turn' : ''}`}>
              <div className="opponent-identity">
                <div className="opponent-avatar">{getAvatarEmoji(opp.avatar)}</div>
                <div style={{ minWidth: 0 }}>
                  <div className="opponent-name">
                    {opp.username} {opp.bot ? '🤖' : ''}
                  </div>
                  <div className="opponent-sub">
                    <span>{opp.tileCount} taş</span>
                    <span>• Skor: <strong>{opp.totalScore}</strong></span>
                    {opp.opened && (
                      <span style={{ color: '#45d994', fontWeight: 700 }}>
                        • {opp.openedByPairs ? 'Çift Açtı' : `Açtı (${opp.openPoints})`}
                      </span>
                    )}
                  </div>
                </div>
              </div>

              <div className="opponent-right">
                {opp.lastDiscard && (
                  <TileView
                    tile={opp.lastDiscard}
                    okeyColor={game.okeyColor}
                    okeyNumber={game.okeyNumber}
                    size="sm"
                  />
                )}
              </div>
            </div>
          );
        })}
      </section>

      {/* CENTER ARENA */}
      <section className="arena-grid">
        {/* DECK + INDICATOR + PREV DISCARD */}
        <div className="center-piles-card">
          <div className="piles-row">
            <div className="pile-slot">
              <span className="pile-label">Ortadan Çek</span>
              <button
                id="btn-draw-deck-stack"
                className={`deck-stack ${isMyTurn && game.phase === 'DRAW' ? 'highlight-action' : ''}`}
                disabled={!isMyTurn || game.phase !== 'DRAW'}
                onClick={() => {
                  sound.playTileClick();
                  sendAction({ type: 'DRAW_DECK' });
                }}
              >
                <span>{game.deckCount}</span>
                <span style={{ fontSize: '0.62rem', opacity: 0.85 }}>TAŞ</span>
              </button>
            </div>

            <div className="pile-slot">
              <span className="pile-label">Gösterge</span>
              {game.indicatorTile ? (
                <TileView
                  tile={game.indicatorTile}
                  okeyColor={game.okeyColor}
                  okeyNumber={game.okeyNumber}
                />
              ) : (
                <div style={{ width: 44, height: 64, opacity: 0.3 }} />
              )}
            </div>
          </div>

          <div style={{ textAlign: 'center', fontSize: '0.78rem', padding: '5px 8px', borderRadius: 8, background: 'rgba(217,160,67,0.16)', color: '#f6cb78', fontWeight: 700 }}>
            ★ OKEY: {colorTr(game.okeyColor)} {game.okeyNumber}
          </div>

          <div className="piles-row" style={{ borderTop: '1px solid rgba(255,240,214,0.12)', paddingTop: 10 }}>
            <div className="pile-slot">
              <span className="pile-label">Yan Taş ({prevPlayer?.username.split(' ')[0]})</span>
              {prevPlayer?.lastDiscard ? (
                <button
                  id="btn-take-discard-tile"
                  className={`discard-take-btn ${isMyTurn && game.phase === 'DRAW' ? 'highlight-action' : ''}`}
                  disabled={!isMyTurn || game.phase !== 'DRAW'}
                  onClick={() => {
                    sound.playTileClick();
                    sendAction({ type: 'DRAW_DISCARD' });
                  }}
                >
                  <TileView
                    tile={prevPlayer.lastDiscard}
                    okeyColor={game.okeyColor}
                    okeyNumber={game.okeyNumber}
                  />
                </button>
              ) : (
                <div style={{ fontSize: '0.75rem', color: 'rgba(247,243,235,0.45)', padding: '18px 0' }}>Boş</div>
              )}
            </div>

            <div className="pile-slot">
              <span className="pile-label">Son Attığın</span>
              {me?.lastDiscard ? (
                <TileView
                  tile={me.lastDiscard}
                  okeyColor={game.okeyColor}
                  okeyNumber={game.okeyNumber}
                />
              ) : (
                <div style={{ fontSize: '0.75rem', color: 'rgba(247,243,235,0.45)', padding: '18px 0' }}>—</div>
              )}
            </div>
          </div>
        </div>

        {/* OPENED MELDS TABLE BOARD */}
        <div className="melds-board">
          <div className="melds-board-header">
            <span>
              <strong>Masadaki Açık Perler ({game.tableMelds.length})</strong>
              {me?.opened && isMyTurn && game.phase === 'PLAY_OR_DISCARD' && selectedIds.length === 1 && (
                <span style={{ color: '#f6cb78', marginLeft: 8 }}>
                  • {swapOkeyMode ? 'Okey almak için pere tıkla!' : 'Seçili taşı işlemek için pere tıkla!'}
                </span>
              )}
            </span>
            <span style={{ fontSize: '0.76rem', opacity: 0.8 }}>
              {game.moveLog[game.moveLog.length - 1] ?? ''}
            </span>
          </div>

          {game.tableMelds.length === 0 ? (
            <div style={{ padding: '48px 16px', textAlign: 'center', color: 'rgba(247,243,235,0.5)', fontSize: '0.9rem' }}>
              Henüz kimse el açmadı. 101 puanlık per veya 5 çift oluşturarak elini açabilirsin.
            </div>
          ) : (
            <div className="melds-wrap">
              {game.tableMelds.map((meld) => {
                const canClick =
                  isMyTurn && game.phase === 'PLAY_OR_DISCARD' && Boolean(me?.opened) && selectedIds.length === 1;
                return (
                  <div
                    key={meld.id}
                    className={`meld-group ${canClick ? 'clickable-layoff' : ''}`}
                    onClick={() => canClick && handleTableMeldClick(meld.id)}
                  >
                    {meld.tiles.map((t) => (
                      <TileView
                        key={t.id}
                        tile={t}
                        okeyColor={game.okeyColor}
                        okeyNumber={game.okeyNumber}
                        size="sm"
                      />
                    ))}
                    <span className="meld-pts-badge">
                      {meld.type === 'PAIR' ? 'Çift' : meld.pointValue}
                    </span>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </section>

      {/* PLAYER DOCK: ACTION STRIP + STAGED MELDS + WOODEN RACK */}
      <section className="player-dock">
        {/* Action Strip */}
        <div className="action-strip">
          <div className="action-group">
            <span className={`turn-banner ${isMyTurn ? 'my-turn' : ''}`}>
              <Clock size={14} />
              {isMyTurn
                ? game.phase === 'DRAW'
                  ? `Sıra Sende — Taş Çek (${secondsLeft}s)`
                  : `Sıra Sende — Oyna / Taş At (${secondsLeft}s)`
                : `Sıra: ${game.players[game.currentSeat]?.username ?? ''} (${secondsLeft}s)`}
            </span>
            <span style={{ fontSize: '0.8rem', color: 'rgba(247,243,235,0.75)' }}>
              Skorun: <strong>{me?.totalScore ?? 0}</strong> {me?.opened ? '• Açık' : '• Kapalı'}
            </span>
          </div>

          <div className="action-group">
            {isMyTurn && game.phase === 'DRAW' && (
              <>
                <button
                  id="btn-draw-deck"
                  className="btn btn-sm btn-primary"
                  onClick={() => {
                    sound.playTileClick();
                    sendAction({ type: 'DRAW_DECK' });
                  }}
                >
                  <ArrowDownToLine size={14} /> Ortadan Çek
                </button>
                {prevPlayer?.lastDiscard && (
                  <button
                    id="btn-draw-discard"
                    className="btn btn-sm btn-emerald"
                    onClick={() => {
                      sound.playTileClick();
                      sendAction({ type: 'DRAW_DISCARD' });
                    }}
                  >
                    Yan Taşı Al
                  </button>
                )}
              </>
            )}

            {isMyTurn && game.phase === 'PLAY_OR_DISCARD' && (
              <>
                {game.mustOpenBecauseTookDiscard && (
                  <button
                    className="btn btn-sm"
                    onClick={() => {
                      sound.playTileClick();
                      sendAction({ type: 'RETURN_DISCARD' });
                    }}
                  >
                    <RotateCcw size={14} /> Yan Taşı Geri Koy
                  </button>
                )}

                <button
                  id="btn-stage-meld"
                  className="btn btn-sm"
                  disabled={selectedIds.length < 2}
                  onClick={handleStageSelected}
                >
                  <Plus size={14} /> Per Ekle{' '}
                  {selectedPreview.valid ? `(${selectedPreview.type === 'PAIR' ? 'Çift' : `${selectedPreview.points}p`})` : ''}
                </button>

                <button
                  id="btn-open-101"
                  className="btn btn-sm btn-emerald"
                  disabled={stagedGroups.length === 0 && selectedIds.length < 3}
                  onClick={handleOpenMelds}
                >
                  <CheckCircle2 size={14} /> {me?.opened ? 'Per İndir' : `101 Aç (${stagedSummary.totalPoints})`}
                </button>

                {(!me?.opened || me?.openedByPairs) && (
                  <button
                    id="btn-open-pairs"
                    className="btn btn-sm"
                    disabled={stagedGroups.length === 0 && selectedIds.length !== 2}
                    onClick={handleOpenPairs}
                  >
                    <Layers size={14} /> Çift Aç ({stagedSummary.pairCount})
                  </button>
                )}

                {me?.opened && (
                  <button
                    className={`btn btn-sm ${swapOkeyMode ? 'btn-primary' : ''}`}
                    onClick={() => setSwapOkeyMode((m) => !m)}
                    title="Masadaki perden Okey taşı almak için 1 taş seçip pere tıklayın"
                  >
                    <Sparkles size={14} /> Okey Al
                  </button>
                )}

                <button
                  id="btn-discard-tile"
                  className="btn btn-sm btn-primary"
                  disabled={selectedIds.length !== 1 || game.mustOpenBecauseTookDiscard}
                  onClick={handleDiscardSelected}
                >
                  <ArrowUpFromLine size={14} /> Taş At
                </button>
              </>
            )}

            {/* Rack Sort Buttons */}
            <button className="btn btn-sm" onClick={() => handleSort('runs')}>Seri Diz</button>
            <button className="btn btn-sm" onClick={() => handleSort('groups')}>Grup Diz</button>
            <button className="btn btn-sm" onClick={() => handleSort('pairs')}>Çift Diz</button>
          </div>
        </div>

        {/* Staged Melds Preview Bar */}
        {stagedGroups.length > 0 && (
          <div className="staged-bar">
            <div className="staged-groups">
              <strong style={{ fontSize: '0.84rem', color: '#f6cb78' }}>
                Hazır Perler — Toplam: {stagedSummary.totalPoints} puan | {stagedSummary.pairCount} çift
              </strong>
              {stagedSummary.details.map((d, idx) => (
                <span key={idx} className="staged-chip">
                  {d.tiles.map((t) => (t.fakeJoker ? '★' : t.number)).join('-')}
                  <strong style={{ color: '#45d994', marginLeft: 3 }}>
                    ({d.preview.type === 'PAIR' ? 'Çift' : `${d.preview.points}p`})
                  </strong>
                  <button
                    style={{ background: 'none', border: 'none', color: '#f26a75', cursor: 'pointer', padding: 0, marginLeft: 4 }}
                    onClick={() => setStagedGroups((prev) => prev.filter((_, i) => i !== idx))}
                  >
                    <X size={13} />
                  </button>
                </span>
              ))}
            </div>
            <button className="btn btn-sm" onClick={() => setStagedGroups([])}>
              <Trash2 size={13} /> Temizle
            </button>
          </div>
        )}

        {/* 2-Row Wooden Istaka */}
        <div className="wooden-rack">
          <div className="rack-row">
            {topRow.map((tile) => (
              <TileView
                key={tile.id}
                tile={tile}
                okeyColor={game.okeyColor}
                okeyNumber={game.okeyNumber}
                selected={selectedIds.includes(tile.id)}
                staged={stagedIdSet.has(tile.id)}
                draggable
                onClick={() => toggleSelect(tile.id)}
                onDragStart={() => handleDragStart(tile.id)}
                onDragOver={(e) => e.preventDefault()}
                onDrop={() => handleDropOnTile(tile.id)}
              />
            ))}
          </div>
          <div className="rack-row">
            {bottomRow.map((tile) => (
              <TileView
                key={tile.id}
                tile={tile}
                okeyColor={game.okeyColor}
                okeyNumber={game.okeyNumber}
                selected={selectedIds.includes(tile.id)}
                staged={stagedIdSet.has(tile.id)}
                draggable
                onClick={() => toggleSelect(tile.id)}
                onDragStart={() => handleDragStart(tile.id)}
                onDragOver={(e) => e.preventDefault()}
                onDrop={() => handleDropOnTile(tile.id)}
              />
            ))}
          </div>
        </div>
      </section>

      {/* FLOATING CHAT DRAWER */}
      {chatOpen && (
        <aside className="chat-drawer">
          <div className="modal-header" style={{ margin: 0, padding: '10px 14px' }}>
            <strong style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
              <MessageSquare size={16} /> Masa Sohbeti
            </strong>
            <button className="btn btn-sm" onClick={() => setChatOpen(false)}><X size={14} /></button>
          </div>
          <div className="chat-messages">
            {chatMessages.map((m, i) => (
              <div key={i}>
                <strong>{getAvatarEmoji(m.avatar)} {m.sender}:</strong> {m.text}
              </div>
            ))}
            {chatMessages.length === 0 && (
              <div style={{ color: 'var(--text-muted)', textAlign: 'center', marginTop: 40 }}>
                Henüz mesaj yok. Hazır mesajlarla sohbeti başlat!
              </div>
            )}
          </div>
          <div className="quick-chat-row">
            {QUICK_MESSAGES.map((qm) => (
              <button key={qm} className="btn btn-sm" style={{ fontSize: '0.72rem', padding: '4px 7px' }} onClick={() => handleSendChat(qm)}>
                {qm}
              </button>
            ))}
          </div>
          <form
            className="chat-input-row"
            onSubmit={(e) => {
              e.preventDefault();
              handleSendChat(chatInput);
            }}
          >
            <input
              className="input"
              style={{ padding: '7px 10px', fontSize: '0.84rem' }}
              placeholder="Mesaj yaz..."
              value={chatInput}
              onChange={(e) => setChatInput(e.target.value)}
            />
            <button type="submit" className="btn btn-sm btn-primary"><Send size={14} /></button>
          </form>
        </aside>
      )}

      {/* END-OF-ROUND / GAME OVER SCOREBOARD */}
      {(game.phase === 'ROUND_OVER' || game.phase === 'GAME_OVER') && game.lastRoundSummary && (
        <ScoreboardModal
          summary={game.lastRoundSummary}
          isGameOver={game.phase === 'GAME_OVER'}
          maxRounds={game.maxRounds}
          onNextRound={() => sendAction({ type: 'NEXT_ROUND' })}
          onLeave={onLeave}
        />
      )}
    </div>
  );
};
