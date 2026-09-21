import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ChatSocket, type NewMessageEvent } from '@/lib/chat-socket';

class FakeWebSocket {
  static OPEN = 1;
  static instances: FakeWebSocket[] = [];
  readyState = FakeWebSocket.OPEN;
  sent: string[] = [];
  onopen: (() => void) | null = null;
  onmessage: ((event: { data: string }) => void) | null = null;
  onclose: ((event: { code: number }) => void) | null = null;
  onerror: (() => void) | null = null;
  constructor(readonly url: string) {
    FakeWebSocket.instances.push(this);
  }
  send(data: string) {
    this.sent.push(data);
  }
  close(code = 1000) {
    this.onclose?.({ code });
  }
  receive(frame: unknown) {
    this.onmessage?.({ data: JSON.stringify(frame) });
  }
}

describe('ChatSocket', () => {
  const handlers = { onStatus: vi.fn(), onMessage: vi.fn(), onReady: vi.fn(), onUnauthorized: vi.fn() };
  const make = () => new ChatSocket({ url: 'ws://api/ws', getToken: () => 'tok', ...handlers });
  const current = () => FakeWebSocket.instances.at(-1)!;

  beforeEach(() => {
    vi.useFakeTimers();
    vi.stubGlobal('WebSocket', FakeWebSocket);
    FakeWebSocket.instances = [];
    Object.values(handlers).forEach((fn) => fn.mockReset());
  });
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('autentica com o 1º frame (token fora da URL) e fica "open" ao receber ready', () => {
    make().start();
    expect(current().url).toBe('ws://api/ws');
    current().onopen?.();
    expect(JSON.parse(current().sent[0]!)).toEqual({ type: 'auth', token: 'tok' });
    current().receive({ type: 'ready', user_id: 1 });
    expect(handlers.onStatus).toHaveBeenLastCalledWith('open');
    expect(handlers.onReady).toHaveBeenCalledOnce();
  });

  it('entrega new_message e ignora frames desconhecidos/inválidos', () => {
    make().start();
    const event: NewMessageEvent = { type: 'new_message', id: 1, conversation_id: 2, sender_id: 3, sender_name: 'x', message: 'oi', is_read: false, created_at: '' };
    current().receive(event);
    current().receive({ type: 'pong' });
    current().onmessage?.({ data: 'não é json' });
    expect(handlers.onMessage).toHaveBeenCalledOnce();
    expect(handlers.onMessage).toHaveBeenCalledWith(event);
  });

  it('reconecta com backoff quando a conexão cai', () => {
    make().start();
    current().receive({ type: 'ready' });
    current().close(1006);
    expect(handlers.onStatus).toHaveBeenLastCalledWith('closed');
    expect(FakeWebSocket.instances).toHaveLength(1);
    vi.advanceTimersByTime(1000); // 1ª tentativa: no máximo 1 s (com jitter)
    expect(FakeWebSocket.instances).toHaveLength(2);
  });

  it('4401 (token recusado) avisa e NÃO reconecta', () => {
    make().start();
    current().close(4401);
    expect(handlers.onUnauthorized).toHaveBeenCalledOnce();
    vi.advanceTimersByTime(60_000);
    expect(FakeWebSocket.instances).toHaveLength(1);
  });

  it('stop() encerra sem tentar reconectar e volta a "idle"', () => {
    const socket = make();
    socket.start();
    socket.stop();
    vi.advanceTimersByTime(60_000);
    expect(FakeWebSocket.instances).toHaveLength(1);
    expect(handlers.onStatus).toHaveBeenLastCalledWith('idle');
  });

  it('envia ping periódico enquanto conectado', () => {
    make().start();
    current().receive({ type: 'ready' });
    vi.advanceTimersByTime(25_000);
    expect(current().sent.map((s) => JSON.parse(s).type)).toContain('ping');
  });

  it('sem token não conecta', () => {
    new ChatSocket({ url: 'ws://api/ws', getToken: () => null, ...handlers }).start();
    expect(FakeWebSocket.instances).toHaveLength(0);
  });
});
