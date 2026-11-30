import type { ChatMessage, PlayerGameView } from '../types/game';

export type GameWsEvent =
  | { type: 'GAME_STATE'; state: PlayerGameView }
  | { type: 'CHAT_HISTORY'; messages: ChatMessage[] }
  | { type: 'CHAT_MESSAGE'; message: ChatMessage }
  | { type: 'ERROR'; message: string };

export class GameSocketClient {
  private ws: WebSocket | null = null;
  private reconnectTimer: number | null = null;
  private intentionallyClosed = false;
  private roomCode = '';
  private username = '';
  private avatar = 'crown';

  private onEvent: (ev: GameWsEvent) => void;
  private onConnectionChange: (connected: boolean) => void;

  constructor(
    onEvent: (ev: GameWsEvent) => void,
    onConnectionChange: (connected: boolean) => void
  ) {
    this.onEvent = onEvent;
    this.onConnectionChange = onConnectionChange;
  }

  connect(roomCode: string, username: string, avatar: string) {
    this.roomCode = roomCode;
    this.username = username;
    this.avatar = avatar;
    this.intentionallyClosed = false;
    this.openSocket();
  }

  private openSocket() {
    if (this.ws) {
      try {
        this.ws.close();
      } catch {
        // ignore
      }
    }
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const url = `${protocol}//${window.location.host}/ws/game`;
    const ws = new WebSocket(url);
    this.ws = ws;

    ws.onopen = () => {
      this.onConnectionChange(true);
      this.send({
        type: 'JOIN_ROOM',
        roomCode: this.roomCode,
        username: this.username,
        avatar: this.avatar,
      });
    };

    ws.onmessage = (event) => {
      try {
        const parsed = JSON.parse(event.data) as GameWsEvent;
        this.onEvent(parsed);
      } catch {
        // ignore malformed frames
      }
    };

    ws.onclose = () => {
      this.onConnectionChange(false);
      if (!this.intentionallyClosed) {
        this.reconnectTimer = window.setTimeout(() => this.openSocket(), 1800);
      }
    };

    ws.onerror = () => {
      ws.close();
    };
  }

  send(payload: Record<string, unknown>) {
    if (this.ws && this.ws.readyState === WebSocket.OPEN) {
      this.ws.send(JSON.stringify(payload));
    }
  }

  disconnect() {
    this.intentionallyClosed = true;
    if (this.reconnectTimer !== null) {
      clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
    if (this.ws) {
      this.send({ type: 'LEAVE_ROOM' });
      this.ws.close();
      this.ws = null;
    }
  }
}
