import { afterEach, describe, expect, it, vi } from 'vitest';

async function loadEnv() {
  vi.resetModules();
  return import('@/lib/env');
}

describe('env', () => {
  afterEach(() => vi.unstubAllEnvs());

  it('usa localhost por padrão e deriva o WebSocket da API', async () => {
    vi.stubEnv('NEXT_PUBLIC_API_URL', '');
    vi.stubEnv('NEXT_PUBLIC_WS_URL', '');
    const env = await loadEnv();
    expect(env.API_URL).toBe('http://localhost:8000');
    expect(env.WS_URL).toBe('ws://localhost:8000/ws');
  });

  it('https vira wss e barras finais são removidas', async () => {
    vi.stubEnv('NEXT_PUBLIC_API_URL', 'https://api.exemplo.com//');
    vi.stubEnv('NEXT_PUBLIC_WS_URL', '');
    const env = await loadEnv();
    expect(env.API_URL).toBe('https://api.exemplo.com');
    expect(env.WS_URL).toBe('wss://api.exemplo.com/ws');
  });

  it('respeita NEXT_PUBLIC_WS_URL quando definido', async () => {
    vi.stubEnv('NEXT_PUBLIC_WS_URL', 'wss://ws.exemplo.com/chat');
    expect((await loadEnv()).WS_URL).toBe('wss://ws.exemplo.com/chat');
  });
});
