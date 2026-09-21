import type { ChatStatus } from '@/lib/chat-status';

/** Evento enviado pelo servidor quando uma mensagem é criada numa conversa do usuário. */
export interface NewMessageEvent {
  type: 'new_message';
  id: number;
  conversation_id: number;
  sender_id: number;
  sender_name: string;
  message: string;
  is_read: boolean;
  created_at: string;
}

interface ChatSocketOptions {
  url: string;
  getToken: () => string | null;
  onStatus: (status: ChatStatus) => void;
  onMessage: (event: NewMessageEvent) => void;
  /** Chamado a cada (re)conexão autenticada — momento de buscar o que se perdeu offline. */
  onReady: () => void;
  /** Servidor recusou o token (expirado/inválido): não adianta reconectar. */
  onUnauthorized: () => void;
}

// Códigos de fechamento definidos pelo backend (app/api/routes/ws.py).
const CLOSE_UNAUTHORIZED = 4401;
const CLOSE_FORBIDDEN_ORIGIN = 4403;

const PING_INTERVAL_MS = 25_000;
const MAX_BACKOFF_MS = 30_000;

/**
 * Cliente do WebSocket do chat.
 *
 * Protocolo: a 1ª mensagem é `{"type":"auth","token":...}` (o token não vai na URL); o servidor
 * responde `ready` e passa a empurrar `new_message` para as conversas do usuário. Reconecta sozinho
 * com backoff exponencial + jitter. O envio de mensagens continua pela API REST (com atualização
 * otimista) — o socket só recebe.
 */
export class ChatSocket {
  private ws: WebSocket | null = null;
  private attempts = 0;
  private retryTimer: ReturnType<typeof setTimeout> | null = null;
  private pingTimer: ReturnType<typeof setInterval> | null = null;
  private stopped = true;

  constructor(private readonly options: ChatSocketOptions) {}

  start(): void {
    this.stopped = false;
    this.connect();
  }

  stop(): void {
    this.stopped = true;
    this.clearTimers();
    const ws = this.ws;
    this.ws = null;
    ws?.close(1000);
    this.options.onStatus('idle');
  }

  private connect(): void {
    const token = this.options.getToken();
    if (this.stopped || !token) return;

    this.options.onStatus('connecting');
    const ws = new WebSocket(this.options.url);
    this.ws = ws;

    ws.onopen = () => ws.send(JSON.stringify({ type: 'auth', token }));

    ws.onmessage = (event: MessageEvent<string>) => {
      let data: { type?: string };
      try {
        data = JSON.parse(event.data);
      } catch {
        return;
      }
      if (data.type === 'ready') {
        this.attempts = 0;
        this.options.onStatus('open');
        this.startPing(ws);
        this.options.onReady();
      } else if (data.type === 'new_message') {
        this.options.onMessage(data as NewMessageEvent);
      }
    };

    ws.onclose = (event: CloseEvent) => {
      this.stopPing();
      if (this.ws === ws) this.ws = null;
      if (this.stopped) return;
      this.options.onStatus('closed');
      if (event.code === CLOSE_UNAUTHORIZED) {
        this.options.onUnauthorized();
        return;
      }
      if (event.code === CLOSE_FORBIDDEN_ORIGIN) return; // configuração de CORS/origem: repetir não resolve
      this.scheduleReconnect();
    };
    // `onerror` é sempre seguido de `onclose`, onde a reconexão é tratada.
    ws.onerror = () => undefined;
  }

  private scheduleReconnect(): void {
    const base = Math.min(MAX_BACKOFF_MS, 1000 * 2 ** this.attempts);
    this.attempts += 1;
    const delay = base / 2 + Math.random() * (base / 2); // jitter: evita reconexões em massa simultâneas
    this.retryTimer = setTimeout(() => this.connect(), delay);
  }

  private startPing(ws: WebSocket): void {
    this.stopPing();
    this.pingTimer = setInterval(() => {
      if (ws.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ type: 'ping' }));
    }, PING_INTERVAL_MS);
  }

  private stopPing(): void {
    if (this.pingTimer) clearInterval(this.pingTimer);
    this.pingTimer = null;
  }

  private clearTimers(): void {
    if (this.retryTimer) clearTimeout(this.retryTimer);
    this.retryTimer = null;
    this.stopPing();
  }
}
