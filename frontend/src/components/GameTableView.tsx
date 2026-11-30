import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowDownToLine,
  ArrowUpFromLine,
  CheckCircle2,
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
  analyzeHandForOpening,
  layoutRackByGroups,
  layoutRackByPairs,
  layoutRackByRuns,
  previewMeldPoints,
  RACK_COLS,
  syncRackSlots,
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

interface PointerDragState {
  slotIdx: number;
  tile: Tile;
  startX: number;
  startY: number;
  x: number;
  y: number;
  active: boolean;
}

type DropHover =
  | { kind: 'slot'; slotIdx: number }
  | { kind: 'discard' }
  | { kind: 'meld'; meldId: string }
  | null;

const QUICK_MESSAGES = ['İyi oyunlar!', 'Tebrikler!', 'Güzel hamle!', 'Hızlı oynayalım', 'Eyvah 202!'];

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
  const [rackSlots, setRackSlots] = useState<(number | null)[]>(() =>
    layoutRackByRuns(initialState.myHand, initialState.okeyColor, initialState.okeyNumber)
  );
  const [lastDrawnTileId, setLastDrawnTileId] = useState<number | null>(null);
  const [selectedIds, setSelectedIds] = useState<number[]>([]);
  const [stagedGroups, setStagedGroups] = useState<number[][]>([]);
  const [swapOkeyMode, setSwapOkeyMode] = useState(false);

  // Smooth mouse + touch pointer drag state
  const [drag, setDrag] = useState<PointerDragState | null>(null);
  const [dropHover, setDropHover] = useState<DropHover>(null);
  const dragRef = useRef<PointerDragState | null>(null);
  const dropHoverRef = useRef<DropHover>(null);

  const [chatOpen, setChatOpen] = useState(false);
  const [chatMessages, setChatMessages] = useState<ChatMessage[]>([]);
  const [chatInput, setChatInput] = useState('');
  const [unreadChat, setUnreadChat] = useState(0);
  const [secondsLeft, setSecondsLeft] = useState(45);

  const socketRef = useRef<GameSocketClient | null>(null);
  const prevPhaseRef = useRef(initialState.phase);
  const prevRoundRef = useRef(initialState.roundNumber);
  const prevLastLogRef = useRef<string>(initialState.moveLog[initialState.moveLog.length - 1] ?? '');

  useEffect(() => {
    const client = new GameSocketClient(
      (ev) => {
        if (ev.type === 'GAME_STATE') {
          setGame(ev.state);
          const latestLog = ev.state.moveLog[ev.state.moveLog.length - 1] ?? '';
          if (latestLog && latestLog !== prevLastLogRef.current) {
            prevLastLogRef.current = latestLog;
            if (latestLog.includes('+101 CEZA')) {
              sound.playError();
              onNotify(latestLog, 'error');
            }
          }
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

  // Synchronize 32-slot rack with server hand
  useEffect(() => {
    const handIds = new Set(game.myHand.map((t) => t.id));
    if (game.roundNumber !== prevRoundRef.current) {
      prevRoundRef.current = game.roundNumber;
      setRackSlots(layoutRackByRuns(game.myHand, game.okeyColor, game.okeyNumber));
      setLastDrawnTileId(null);
      setSelectedIds([]);
      setStagedGroups([]);
      return;
    }

    setRackSlots((prev) => {
      const { slots, newlyAddedId } = syncRackSlots(prev, game.myHand);
      if (newlyAddedId !== null) {
        setLastDrawnTileId(newlyAddedId);
      }
      return slots;
    });
    setSelectedIds((prev) => prev.filter((id) => handIds.has(id)));
    setStagedGroups((prev) => prev.map((g) => g.filter((id) => handIds.has(id))).filter((g) => g.length > 0));
  }, [game.myHand, game.roundNumber, game.okeyColor, game.okeyNumber]);

  useEffect(() => {
    const update = () => setSecondsLeft(Math.max(0, Math.ceil((game.turnDeadlineMs - Date.now()) / 1000)));
    update();
    const id = window.setInterval(update, 500);
    return () => clearInterval(id);
  }, [game.turnDeadlineMs]);

  const tileById = useMemo(() => {
    const map = new Map<number, Tile>();
    for (const t of game.myHand) map.set(t.id, t);
    return map;
  }, [game.myHand]);

  const stagedIdSet = useMemo(() => {
    const set = new Set<number>();
    stagedGroups.forEach((g) => g.forEach((id) => set.add(id)));
    return set;
  }, [stagedGroups]);

  // Authentic Turkish 101 Okey right-to-left (counter-clockwise) seat order:
  // Bottom (me) -> Right (next) -> Top -> Left (previous) -> Bottom (me)
  const mySeat = game.viewerSeat;
  const me = game.players[mySeat];
  const rightP = game.players[(mySeat + 1) % 4];
  const topP = game.players[(mySeat + 2) % 4];
  const leftP = game.players[(mySeat + 3) % 4];

  const isMyTurn = game.currentSeat === mySeat && (game.phase === 'DRAW' || game.phase === 'PLAY_OR_DISCARD');
  const canDiscardNow = isMyTurn && game.phase === 'PLAY_OR_DISCARD' && !game.mustOpenBecauseTookDiscard;
  const minOpenPoints = game.minOpenPoints || 101;
  const minOpenPairs = game.minOpenPairs || 5;

  const selectedTiles = selectedIds.map((id) => tileById.get(id)).filter((t): t is Tile => Boolean(t));
  const selectedPreview = useMemo(
    () => previewMeldPoints(selectedTiles, game.okeyColor, game.okeyNumber),
    [selectedTiles, game.okeyColor, game.okeyNumber]
  );

  const stagedSummary = useMemo(() => {
    let totalPoints = 0;
    let pairCount = 0;
    const details = stagedGroups.map((ids) => {
      const tiles = ids.map((id) => tileById.get(id)).filter((t): t is Tile => Boolean(t));
      const p = previewMeldPoints(tiles, game.okeyColor, game.okeyNumber);
      if (p.valid && p.type === 'PAIR') pairCount++;
      if (p.valid && (p.type === 'RUN' || p.type === 'GROUP')) totalPoints += p.points;
      return { ids, tiles, preview: p };
    });
    return { totalPoints, pairCount, details };
  }, [stagedGroups, tileById, game.okeyColor, game.okeyNumber]);

  const handAnalysis = useMemo(
    () => analyzeHandForOpening(rackSlots, game.myHand, game.okeyColor, game.okeyNumber, minOpenPoints, minOpenPairs),
    [rackSlots, game.myHand, game.okeyColor, game.okeyNumber, minOpenPoints, minOpenPairs]
  );

  const liveOpenPoints = stagedGroups.length > 0 ? stagedSummary.totalPoints : handAnalysis.meldPoints;
  const livePairCount = stagedGroups.length > 0 ? stagedSummary.pairCount : handAnalysis.pairCount;

  const runGroupMelds = game.tableMelds.filter((m) => m.type !== 'PAIR');
  const pairMelds = game.tableMelds.filter((m) => m.type === 'PAIR');

  const sendAction = (payload: Record<string, unknown>) => socketRef.current?.send(payload);

  const discardTileById = (tileId: number) => {
    if (!isMyTurn) {
      sound.playError();
      onNotify(`Sıra henüz sende değil (${game.players[game.currentSeat]?.username ?? ''} oynuyor).`, 'error');
      return;
    }
    if (game.phase !== 'PLAY_OR_DISCARD') {
      sound.playError();
      onNotify('Taş atmadan önce ortadan veya soldan taş çekmelisin!', 'error');
      return;
    }
    if (game.mustOpenBecauseTookDiscard) {
      sound.playError();
      onNotify('Yan taş aldığın için önce elini açmalı veya Geri Koy’a basmalısın.', 'error');
      return;
    }
    sound.playDiscard();
    setLastDrawnTileId(null);
    sendAction({ type: 'DISCARD', tileId });
    setSelectedIds([]);
  };

  const toggleSelect = (id: number) => {
    if (stagedIdSet.has(id)) return;
    sound.playTileClick();
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  // Global Pointer Events listeners for buttery-smooth drag-and-drop on BOTH desktop & touch!
  useEffect(() => {
    const detectHover = (x: number, y: number): DropHover => {
      const els = document.elementsFromPoint(x, y);
      for (const el of els) {
        const htmlEl = el as HTMLElement;
        if (htmlEl.dataset?.discardZone === 'true') {
          return { kind: 'discard' };
        }
        if (htmlEl.dataset?.meldId) {
          return { kind: 'meld', meldId: htmlEl.dataset.meldId };
        }
        if (htmlEl.dataset?.slotIdx !== undefined) {
          return { kind: 'slot', slotIdx: Number(htmlEl.dataset.slotIdx) };
        }
      }
      return null;
    };

    const handleMove = (e: PointerEvent) => {
      const cur = dragRef.current;
      if (!cur) return;
      const dist = Math.hypot(e.clientX - cur.startX, e.clientY - cur.startY);
      const active = cur.active || dist >= 6;
      const updated: PointerDragState = { ...cur, x: e.clientX, y: e.clientY, active };
      dragRef.current = updated;
      setDrag(updated);

      if (active) {
        const hover = detectHover(e.clientX, e.clientY);
        dropHoverRef.current = hover;
        setDropHover(hover);
      }
    };

    const handleUp = () => {
      const cur = dragRef.current;
      if (!cur) return;
      const hover = dropHoverRef.current;
      dragRef.current = null;
      dropHoverRef.current = null;
      setDrag(null);
      setDropHover(null);

      if (!cur.active) {
        // Short click/tap -> toggle selection
        toggleSelect(cur.tile.id);
        return;
      }

      if (hover?.kind === 'discard') {
        discardTileById(cur.tile.id);
      } else if (hover?.kind === 'meld') {
        if (isMyTurn && game.phase === 'PLAY_OR_DISCARD' && me?.opened) {
          sound.playTileClick();
          sendAction({ type: swapOkeyMode ? 'SWAP_OKEY' : 'LAY_OFF', tileId: cur.tile.id, meldId: hover.meldId });
          setSwapOkeyMode(false);
          setSelectedIds([]);
        } else {
          sound.playError();
          onNotify('Masadaki pere taş işlemek için önce elini açmalısın.', 'error');
        }
      } else if (hover?.kind === 'slot' && hover.slotIdx !== cur.slotIdx) {
        setRackSlots((prev) => {
          const next = [...prev];
          const tmp = next[hover.slotIdx];
          next[hover.slotIdx] = next[cur.slotIdx];
          next[cur.slotIdx] = tmp;
          return next;
        });
        sound.playTileClick();
      }
    };

    window.addEventListener('pointermove', handleMove);
    window.addEventListener('pointerup', handleUp);
    window.addEventListener('pointercancel', handleUp);
    return () => {
      window.removeEventListener('pointermove', handleMove);
      window.removeEventListener('pointerup', handleUp);
      window.removeEventListener('pointercancel', handleUp);
    };
  }, [isMyTurn, game.phase, game.mustOpenBecauseTookDiscard, game.currentSeat, me?.opened, swapOkeyMode, stagedIdSet]);

  const handleTilePointerDown = (slotIdx: number, tile: Tile, e: React.PointerEvent) => {
    if (e.button !== 0 && e.pointerType === 'mouse') return;
    if (stagedIdSet.has(tile.id)) return;
    e.preventDefault();
    const initial: PointerDragState = {
      slotIdx,
      tile,
      startX: e.clientX,
      startY: e.clientY,
      x: e.clientX,
      y: e.clientY,
      active: false,
    };
    dragRef.current = initial;
    setDrag(initial);
  };

  const handleDrawDeck = () => {
    if (!isMyTurn) {
      sound.playError();
      onNotify(`Sıra henüz sende değil (${game.players[game.currentSeat]?.username ?? ''} oynuyor).`, 'error');
      return;
    }
    if (game.phase !== 'DRAW') {
      sound.playError();
      onNotify('Elinde zaten fazla taş var — önce 1 taş seçip Taş At veya sağ alta sürükle!', 'error');
      return;
    }
    sound.playTileClick();
    sendAction({ type: 'DRAW_DECK' });
  };

  const handleDrawDiscard = () => {
    if (!isMyTurn) {
      sound.playError();
      onNotify(`Sıra henüz sende değil (${game.players[game.currentSeat]?.username ?? ''} oynuyor).`, 'error');
      return;
    }
    if (game.phase !== 'DRAW') {
      sound.playError();
      onNotify('Önce elinden 1 taş atmalısın!', 'error');
      return;
    }
    sound.playTileClick();
    sendAction({ type: 'DRAW_DISCARD' });
  };

  const handleSort = (mode: 'runs' | 'groups' | 'pairs') => {
    sound.playTileClick();
    setLastDrawnTileId(null);
    const nextSlots =
      mode === 'runs'
        ? layoutRackByRuns(game.myHand, game.okeyColor, game.okeyNumber)
        : mode === 'groups'
          ? layoutRackByGroups(game.myHand, game.okeyColor, game.okeyNumber)
          : layoutRackByPairs(game.myHand, game.okeyColor, game.okeyNumber);
    setRackSlots(nextSlots);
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
    let groups: number[][] = [];
    if (stagedGroups.length > 0) {
      groups = stagedGroups;
    } else if (
      me?.opened &&
      selectedIds.length >= 3 &&
      selectedPreview.valid &&
      (selectedPreview.type === 'RUN' || selectedPreview.type === 'GROUP')
    ) {
      groups = [selectedIds];
    } else if (handAnalysis.meldGroups.length > 0) {
      if (!me?.opened && handAnalysis.meldPoints < minOpenPoints) {
        sound.playError();
        onNotify(
          `El açmak için en az ${minOpenPoints} puan gerekiyor (Elindeki geçerli per toplamı: ${handAnalysis.meldPoints} puan).`,
          'error'
        );
        return;
      }
      groups = handAnalysis.meldGroups;
    } else {
      sound.playError();
      onNotify('Elinde henüz geçerli bir Seri veya Grup per bulunmuyor.', 'error');
      return;
    }

    sound.playOpenHand();
    sendAction({ type: 'OPEN_MELDS', groups });
    setStagedGroups([]);
    setSelectedIds([]);
  };

  const handleOpenPairs = () => {
    const canLayOffPairs = Boolean(me?.openedByPairs) || (Boolean(me?.opened) && pairMelds.length > 0);
    let groups: number[][] = [];
    if (stagedGroups.length > 0) {
      groups = stagedGroups;
    } else if (
      canLayOffPairs &&
      selectedIds.length === 2 &&
      selectedPreview.valid &&
      selectedPreview.type === 'PAIR'
    ) {
      groups = [selectedIds];
    } else if (handAnalysis.pairGroups.length > 0) {
      if (!me?.opened && handAnalysis.pairCount < minOpenPairs) {
        sound.playError();
        onNotify(
          `Çift açmak için en az ${minOpenPairs} çift gerekiyor (Elindeki geçerli çift: ${handAnalysis.pairCount}).`,
          'error'
        );
        return;
      }
      groups = handAnalysis.pairGroups;
    } else {
      sound.playError();
      onNotify('Elinde henüz geçerli bir çift bulunmuyor.', 'error');
      return;
    }

    sound.playOpenHand();
    sendAction({ type: 'OPEN_PAIRS', groups });
    setStagedGroups([]);
    setSelectedIds([]);
  };

  const handleDiscardSelected = () => {
    if (selectedIds.length !== 1) return;
    discardTileById(selectedIds[0]);
  };

  const handleTableMeldClick = (meldId: string) => {
    if (!isMyTurn || game.phase !== 'PLAY_OR_DISCARD' || !me?.opened || selectedIds.length !== 1) return;
    sound.playTileClick();
    sendAction({ type: swapOkeyMode ? 'SWAP_OKEY' : 'LAY_OFF', tileId: selectedIds[0], meldId });
    setSwapOkeyMode(false);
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

  const renderRackRow = (start: number) => (
    <div className="rack-row">
      {Array.from({ length: RACK_COLS }, (_, offset) => {
        const slotIdx = start + offset;
        const tid = rackSlots[slotIdx];
        const tile = tid !== null ? tileById.get(tid) : undefined;
        const isHovered = dropHover?.kind === 'slot' && dropHover.slotIdx === slotIdx;
        const isBeingDragged = Boolean(drag?.active && drag.slotIdx === slotIdx);

        return (
          <div
            key={slotIdx}
            data-slot-idx={slotIdx}
            className={`rack-slot ${isHovered ? 'drag-over' : ''}`}
          >
            {tile && (
              <TileView
                tile={tile}
                okeyColor={game.okeyColor}
                okeyNumber={game.okeyNumber}
                selected={selectedIds.includes(tile.id)}
                staged={stagedIdSet.has(tile.id)}
                justDrawn={tile.id === lastDrawnTileId}
                dragging={isBeingDragged}
                interactive
                onPointerDown={(e) => handleTilePointerDown(slotIdx, tile, e)}
              />
            )}
          </div>
        );
      })}
    </div>
  );

  const isDraggingActive = Boolean(drag?.active);
  const isHoveringDiscard = dropHover?.kind === 'discard';

  return (
    <div className="table-shell">
      {/* TOP HUD */}
      <header className="table-topbar">
        <div className="table-room-info">
          <button className="room-code-pill" onClick={handleCopyCode} title="Oda kodunu kopyala">
            <Copy size={12} /> {game.roomCode}
          </button>
          <span style={{ fontSize: '0.76rem', color: connected ? '#67e84f' : '#ff6674', display: 'inline-flex', alignItems: 'center', gap: 4 }}>
            {connected ? <Wifi size={13} /> : <WifiOff size={13} />} <span className="hide-on-mobile">{connected ? 'Canlı' : '...'}</span>
          </span>
        </div>

        {topP && (
          <div className={`player-pill ${game.currentSeat === topP.seat && (game.phase === 'DRAW' || game.phase === 'PLAY_OR_DISCARD') ? 'active-turn' : ''}`}>
            <div className="opponent-avatar">{getAvatarEmoji(topP.avatar)}</div>
            <div style={{ minWidth: 0 }}>
              <div className="opponent-name">{topP.username}</div>
              <div className="opponent-sub">
                {topP.totalScore}p {topP.opened ? '• Açık' : ''}
                {topP.inRoundPenalty > 0 ? ` • +${topP.inRoundPenalty}` : ''}
              </div>
            </div>
            <span className="pill-count-badge">{topP.tileCount}</span>
          </div>
        )}

        <div className="top-hud-right">
          <button className="btn btn-sm btn-emerald" onClick={onOpenFriends} title="Arkadaş Davet Et">
            <Users size={13} /> <span className="hide-on-mobile">Davet</span>
          </button>
          <button className="btn btn-sm" onClick={() => { setChatOpen((o) => !o); setUnreadChat(0); }} title="Sohbet">
            <MessageSquare size={13} /> {unreadChat > 0 ? unreadChat : ''}
          </button>
          <button className="btn btn-sm" onClick={onOpenSettings} title="Ayarlar"><Settings size={13} /></button>
          <button id="btn-leave-table" className="btn btn-sm btn-danger" onClick={onLeave} title="Masadan Ayrıl"><LogOut size={13} /></button>
        </div>
      </header>

      {game.phase === 'WAITING_FOR_PLAYERS' && (
        <div style={{ maxWidth: 560, margin: '20px auto', padding: 18, borderRadius: 14, background: 'rgba(12,32,58,0.9)', border: '1.5px solid rgba(130,190,255,0.35)', textAlign: 'center' }}>
          <h3>Oyuncular Bekleniyor — Kod: {game.roomCode}</h3>
          <div style={{ display: 'flex', gap: 8, justifyContent: 'center', marginTop: 12 }}>
            <button className="btn btn-sm" onClick={handleCopyCode}><Copy size={14} /> Kodu Kopyala</button>
            <button id="btn-start-waiting" className="btn btn-sm btn-primary" onClick={() => sendAction({ type: 'NEXT_ROUND' })}><Play size={14} /> Hemen Başlat</button>
          </div>
        </div>
      )}

      {/* MIDDLE STAGE: LEFT SEAT (Previous) | 3-ZONE NAVY BOARD | RIGHT SEAT (Next) */}
      <main className="middle-stage">
        <aside className="side-seat">
          <div className="discard-corner">
            <span className="arrow-badge">&gt;</span>
            {topP?.lastDiscard && <TileView tile={topP.lastDiscard} okeyColor={game.okeyColor} okeyNumber={game.okeyNumber} size="sm" />}
          </div>
          {leftP && (
            <div className={`side-pill ${game.currentSeat === leftP.seat && (game.phase === 'DRAW' || game.phase === 'PLAY_OR_DISCARD') ? 'active-turn' : ''}`}>
              <div className="opponent-avatar" style={{ width: 28, height: 28, fontSize: '1rem' }}>{getAvatarEmoji(leftP.avatar)}</div>
              <div style={{ fontSize: '0.64rem', fontWeight: 800, lineHeight: 1.1 }}>{leftP.username}</div>
              <div style={{ fontSize: '0.62rem', color: '#67e84f', fontWeight: 700 }}>{leftP.totalScore}p</div>
              {leftP.inRoundPenalty > 0 && <div style={{ fontSize: '0.58rem', color: '#ff6674', fontWeight: 800 }}>+{leftP.inRoundPenalty}</div>}
              <div style={{ fontSize: '0.62rem', color: '#ffd262', fontWeight: 800 }}>{leftP.tileCount}</div>
            </div>
          )}
          <div className="discard-corner" title="Soldan atılan yan taş (sıra sendeyken alabilirsin)">
            {leftP?.lastDiscard && (
              <button
                id="btn-take-discard-tile"
                className={`discard-take-btn ${isMyTurn && game.phase === 'DRAW' ? 'highlight-action' : ''}`}
                onClick={handleDrawDiscard}
              >
                <TileView tile={leftP.lastDiscard} okeyColor={game.okeyColor} okeyNumber={game.okeyNumber} size="sm" />
              </button>
            )}
            <span className="arrow-badge">&gt;</span>
          </div>
        </aside>

        {/* 3-ZONE BOARD */}
        <section className="board-3zone">
          <div className="navy-grid navy-grid-main">
            {runGroupMelds.map((meld) => {
              const canClick = isMyTurn && game.phase === 'PLAY_OR_DISCARD' && Boolean(me?.opened) && selectedIds.length === 1;
              const isDropHover = dropHover?.kind === 'meld' && dropHover.meldId === meld.id;
              return (
                <div
                  key={meld.id}
                  data-meld-id={meld.id}
                  className={`meld-group ${canClick || isDropHover ? 'clickable-layoff' : ''}`}
                  onClick={() => canClick && handleTableMeldClick(meld.id)}
                >
                  {meld.tiles.map((t) => <TileView key={t.id} tile={t} okeyColor={game.okeyColor} okeyNumber={game.okeyNumber} size="sm" />)}
                  <span className="meld-pts-badge">{meld.pointValue}</span>
                </div>
              );
            })}
          </div>

          <div className="center-strip">
            <div className="mode-badges">
              <div className="mbadge mb-blue">101 Okey</div>
              <div className={`mbadge ${game.katlamali ? 'mb-red' : 'mb-green'}`}>
                {game.katlamali ? 'Katlamalı' : 'Katlamasız'}
              </div>
              {game.katlamali && minOpenPoints > 101 && (
                <div className="mbadge mb-red">Min {minOpenPoints}</div>
              )}
              <div className="mbadge mb-blue">{Math.max(1, game.roundNumber)}/{game.maxRounds} El</div>
            </div>

            {game.indicatorTile && <TileView tile={game.indicatorTile} okeyColor={game.okeyColor} okeyNumber={game.okeyNumber} />}

            <button
              id="btn-draw-deck-stack"
              className={`deck-stack ${isMyTurn && game.phase === 'DRAW' ? 'highlight-action' : ''}`}
              onClick={handleDrawDeck}
              title="Ortadan Taş Çek"
            >
              <span>{game.deckCount}</span>
              <span style={{ fontSize: '0.58rem', color: '#697a8f' }}>ÇEK</span>
            </button>
          </div>

          <div className="navy-grid navy-grid-pairs">
            <div className="pairs-header">ÇİFTLER ({pairMelds.length})</div>
            <div className="pairs-grid">
              {pairMelds.map((meld) => (
                <div key={meld.id} className="meld-group pair-meld-group">
                  {meld.tiles.map((t) => <TileView key={t.id} tile={t} okeyColor={game.okeyColor} okeyNumber={game.okeyNumber} size="sm" />)}
                </div>
              ))}
            </div>
          </div>
        </section>

        <aside className="side-seat">
          <div className="discard-corner">
            <span className="arrow-badge">&lt;</span>
            {rightP?.lastDiscard && <TileView tile={rightP.lastDiscard} okeyColor={game.okeyColor} okeyNumber={game.okeyNumber} size="sm" />}
          </div>
          {rightP && (
            <div className={`side-pill ${game.currentSeat === rightP.seat && (game.phase === 'DRAW' || game.phase === 'PLAY_OR_DISCARD') ? 'active-turn' : ''}`}>
              <div className="opponent-avatar" style={{ width: 28, height: 28, fontSize: '1rem' }}>{getAvatarEmoji(rightP.avatar)}</div>
              <div style={{ fontSize: '0.64rem', fontWeight: 800, lineHeight: 1.1 }}>{rightP.username}</div>
              <div style={{ fontSize: '0.62rem', color: '#67e84f', fontWeight: 700 }}>{rightP.totalScore}p</div>
              {rightP.inRoundPenalty > 0 && <div style={{ fontSize: '0.58rem', color: '#ff6674', fontWeight: 800 }}>+{rightP.inRoundPenalty}</div>}
              <div style={{ fontSize: '0.62rem', color: '#ffd262', fontWeight: 800 }}>{rightP.tileCount}</div>
            </div>
          )}
          <div
            id="my-discard-drop"
            data-discard-zone="true"
            className={`discard-corner discard-drop-zone ${isDraggingActive && canDiscardNow ? 'ready' : ''} ${isHoveringDiscard ? 'hover' : ''}`}
            title="Taş atmak için buraya sürükleyip bırakın"
          >
            {me?.lastDiscard && <TileView tile={me.lastDiscard} okeyColor={game.okeyColor} okeyNumber={game.okeyNumber} size="sm" />}
            <span className="arrow-badge">&lt;</span>
          </div>
        </aside>
      </main>

      {/* LARGE GLOWING DROP ZONE WHEN DRAGGING A TILE TO DISCARD */}
      {isDraggingActive && canDiscardNow && (
        <div
          data-discard-zone="true"
          className={`discard-banner-drop ${isHoveringDiscard ? 'hover' : ''}`}
        >
          <ArrowUpFromLine size={18} /> TAŞ AT (BURAYA BIRAK)
        </div>
      )}

      {/* FLOATING PHYSICAL GHOST TILE FOLLOWING MOUSE / FINGER */}
      {drag?.active && (
        <div className="drag-ghost-tile" style={{ left: drag.x, top: drag.y }}>
          <TileView
            tile={drag.tile}
            okeyColor={game.okeyColor}
            okeyNumber={game.okeyNumber}
          />
        </div>
      )}

      {/* BOTTOM DOCK */}
      <footer className="player-dock">
        <div className="action-strip">
          <div className="action-group">
            {me && (
              <div className={`player-pill ${isMyTurn ? 'active-turn' : ''}`}>
                <div className="opponent-avatar">{getAvatarEmoji(me.avatar)}</div>
                <div>
                  <div className="opponent-name">{me.username}</div>
                  <div className="opponent-sub">
                    Skor: {me.totalScore} • {me.opened ? 'Açık' : 'Kapalı'}
                    {me.inRoundPenalty > 0 ? ` • +${me.inRoundPenalty} Ceza` : ''}
                  </div>
                </div>
                <span className="pill-count-badge">{secondsLeft}s</span>
              </div>
            )}
            <span className={`phase-chip ${isMyTurn && game.phase === 'DRAW' ? 'draw-now' : ''}`}>
              {isMyTurn
                ? game.phase === 'DRAW'
                  ? '✨ Sıra Sende: Ortadan veya Soldan Taş Çek!'
                  : game.mustOpenBecauseTookDiscard
                    ? '⚠️ Yan Taşı Aldın: Bu Taşla El Aç veya Geri Koy (+101 Ceza)'
                    : '👉 Sıra Sende: Taşı Sürükleyip At veya Per Aç'
                : `⏳ Sıra: ${game.players[game.currentSeat]?.username ?? ''}`}
            </span>
          </div>

          <div className="action-group">
            <span style={{ fontSize: '0.75rem', fontWeight: 800, color: '#ffd262', padding: '3px 8px', borderRadius: 6, background: 'rgba(0,0,0,0.38)' }}>
              ★ OKEY: {colorTr(game.okeyColor)} {game.okeyNumber}
            </span>

            <span
              style={{
                fontSize: '0.75rem',
                fontWeight: 800,
                padding: '3px 8px',
                borderRadius: 6,
                background: liveOpenPoints >= minOpenPoints ? 'rgba(39,168,111,0.3)' : 'rgba(0,0,0,0.38)',
                border: liveOpenPoints >= minOpenPoints ? '1px solid #63e34f' : '1px solid rgba(255,255,255,0.16)',
                color: liveOpenPoints >= minOpenPoints ? '#8ff57f' : '#e6eef8',
              }}
              title={`Elindeki geçerli Seri ve Grup perlerin toplam puanı (Açmak için en az ${minOpenPoints})`}
            >
              El: {liveOpenPoints}/{minOpenPoints}
            </span>

            <span
              style={{
                fontSize: '0.75rem',
                fontWeight: 800,
                padding: '3px 8px',
                borderRadius: 6,
                background: livePairCount >= minOpenPairs ? 'rgba(39,168,111,0.3)' : 'rgba(0,0,0,0.38)',
                border: livePairCount >= minOpenPairs ? '1px solid #63e34f' : '1px solid rgba(255,255,255,0.16)',
                color: livePairCount >= minOpenPairs ? '#8ff57f' : '#e6eef8',
              }}
              title={`Elindeki geçerli çift sayısı (Açmak için en az ${minOpenPairs} çift)`}
            >
              Çift: {livePairCount}/{minOpenPairs}
            </span>

            {isMyTurn && game.phase === 'DRAW' && (
              <>
                <button id="btn-draw-deck" className="btn btn-sm btn-primary" onClick={handleDrawDeck}>
                  <ArrowDownToLine size={13} /> Ortadan Çek
                </button>
                {leftP?.lastDiscard && (
                  <button id="btn-draw-discard" className="btn btn-sm btn-emerald" onClick={handleDrawDiscard}>
                    Yan Taşı Al
                  </button>
                )}
              </>
            )}

            {isMyTurn && game.phase === 'PLAY_OR_DISCARD' && (
              <>
                {game.mustOpenBecauseTookDiscard && (
                  <button
                    className="btn btn-sm btn-danger"
                    onClick={() => { sound.playTileClick(); sendAction({ type: 'RETURN_DISCARD' }); }}
                    title="Yandan aldığın taşla el açamadığın için geri koyarsan +101 ceza puanı yazılır"
                  >
                    <RotateCcw size={13} /> Geri Koy (+101)
                  </button>
                )}
                <button id="btn-stage-meld" className="btn btn-sm" disabled={selectedIds.length < 2} onClick={handleStageSelected}>
                  <Plus size={13} /> Per Ekle {selectedPreview.valid ? `(${selectedPreview.type === 'PAIR' ? 'Çift' : `${selectedPreview.points}p`})` : ''}
                </button>
                {!me?.openedByPairs && (
                  <button
                    id="btn-open-101"
                    className={`btn btn-sm ${me?.opened || liveOpenPoints >= minOpenPoints ? 'btn-emerald' : ''}`}
                    onClick={handleOpenMelds}
                  >
                    <CheckCircle2 size={13} /> {me?.opened ? `Per İndir (${liveOpenPoints})` : `${minOpenPoints} Aç (${liveOpenPoints})`}
                  </button>
                )}
                {(!me?.opened || me?.openedByPairs || pairMelds.length > 0) && (
                  <button
                    id="btn-open-pairs"
                    className={`btn btn-sm ${(!me?.opened && livePairCount >= minOpenPairs) || (me?.opened && livePairCount > 0) ? 'btn-emerald' : ''}`}
                    onClick={handleOpenPairs}
                    title={me?.opened && !me?.openedByPairs ? 'Masada çift açıldığı için elindeki çiftleri işleyebilirsin' : undefined}
                  >
                    <Layers size={13} />{' '}
                    {!me?.opened
                      ? `Çift Aç (${livePairCount})`
                      : me?.openedByPairs
                        ? `Çift İndir (${livePairCount})`
                        : `Çift İşle (${livePairCount})`}
                  </button>
                )}
                {me?.opened && (
                  <button className={`btn btn-sm ${swapOkeyMode ? 'btn-primary' : ''}`} onClick={() => setSwapOkeyMode((m) => !m)}>
                    <Sparkles size={13} /> Okey Al
                  </button>
                )}
                <button id="btn-discard-tile" className="btn btn-sm btn-primary" disabled={selectedIds.length !== 1 || game.mustOpenBecauseTookDiscard} onClick={handleDiscardSelected}>
                  <ArrowUpFromLine size={13} /> Taş At
                </button>
              </>
            )}

            <button className="btn btn-sm" onClick={() => handleSort('groups')}>Grup Diz</button>
          </div>
        </div>

        {stagedGroups.length > 0 && (
          <div className="staged-bar">
            <div className="staged-groups">
              <strong style={{ color: '#ffcf4d' }}>Hazır Perler: {stagedSummary.totalPoints} puan | {stagedSummary.pairCount} çift</strong>
              {stagedSummary.details.map((d, idx) => (
                <span key={idx} className="staged-chip">
                  {d.tiles.map((t) => (t.fakeJoker ? '★' : t.number)).join('-')}
                  <strong style={{ color: '#63e34f' }}>({d.preview.type === 'PAIR' ? 'Çift' : `${d.preview.points}p`})</strong>
                  <button style={{ background: 'none', border: 'none', color: '#ff6674', cursor: 'pointer', padding: 0 }} onClick={() => setStagedGroups((prev) => prev.filter((_, i) => i !== idx))}>
                    <X size={12} />
                  </button>
                </span>
              ))}
            </div>
            <button className="btn btn-sm" onClick={() => setStagedGroups([])}><Trash2 size={12} /> Temizle</button>
          </div>
        )}

        {/* FLANKED ORNATE 32-SLOT (2x16) WOODEN RACK */}
        <div className="rack-shell">
          <button className="side-sort-btn side-sort-runs" onClick={() => handleSort('runs')}>
            <span className="mini-tiles-icon">
              <span className="mini-t">1</span><span className="mini-t">2</span><span className="mini-t">3</span>
            </span>
            <span>SERİ <br />DİZ</span>
          </button>

          <div className="wooden-rack">
            {renderRackRow(0)}
            {renderRackRow(RACK_COLS)}
          </div>

          <button className="side-sort-btn side-sort-pairs" onClick={() => handleSort('pairs')}>
            <span className="mini-tiles-icon">
              <span className="mini-t">5</span><span className="mini-t">5</span>
            </span>
            <span>ÇİFT <br />DİZ</span>
          </button>
        </div>
      </footer>

      {chatOpen && (
        <aside className="chat-drawer">
          <div className="modal-header" style={{ margin: 0, padding: '10px 14px' }}>
            <strong style={{ display: 'flex', alignItems: 'center', gap: 6 }}><MessageSquare size={15} /> Masa Sohbeti</strong>
            <button className="btn btn-sm" onClick={() => setChatOpen(false)}><X size={13} /></button>
          </div>
          <div className="chat-messages">
            {chatMessages.map((m, i) => <div key={i}><strong>{getAvatarEmoji(m.avatar)} {m.sender}:</strong> {m.text}</div>)}
            {chatMessages.length === 0 && <div style={{ opacity: 0.6, textAlign: 'center', marginTop: 40 }}>Henüz mesaj yok.</div>}
          </div>
          <div className="quick-chat-row">
            {QUICK_MESSAGES.map((qm) => <button key={qm} className="btn btn-sm" style={{ fontSize: '0.7rem', padding: '4px 7px' }} onClick={() => handleSendChat(qm)}>{qm}</button>)}
          </div>
          <form className="chat-input-row" onSubmit={(e) => { e.preventDefault(); handleSendChat(chatInput); }}>
            <input className="input" style={{ padding: '7px 10px', fontSize: '0.84rem' }} placeholder="Mesaj yaz..." value={chatInput} onChange={(e) => setChatInput(e.target.value)} />
            <button type="submit" className="btn btn-sm btn-primary"><Send size={13} /></button>
          </form>
        </aside>
      )}

      {(game.phase === 'ROUND_OVER' || game.phase === 'GAME_OVER') && game.lastRoundSummary && (
        <ScoreboardModal summary={game.lastRoundSummary} isGameOver={game.phase === 'GAME_OVER'} maxRounds={game.maxRounds} onNextRound={() => sendAction({ type: 'NEXT_ROUND' })} onLeave={onLeave} />
      )}
    </div>
  );
};
