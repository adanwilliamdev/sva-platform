import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { api, setUnauthorizedHandler } from '@/lib/api-client';
import { ApiError, detailFromBody, getErrorMessage } from '@/lib/errors';
import { tokenStore } from '@/lib/token';

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

describe('api client', () => {
  const fetchMock = vi.fn<typeof fetch>();

  beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock);
    fetchMock.mockReset();
    tokenStore.clear();
    setUnauthorizedHandler(null);
  });
  afterEach(() => vi.unstubAllGlobals());

  const lastRequest = () => {
    const [url, init] = fetchMock.mock.calls.at(-1) as [URL, RequestInit];
    return { url, init, headers: init.headers as Headers };
  };

  it('envia JSON e o token Bearer', async () => {
    tokenStore.set('abc');
    fetchMock.mockResolvedValue(json({ ok: true }));
    await api.post('/jobs/', { title: 'X' });
    const { url, init, headers } = lastRequest();
    expect(url.pathname).toBe('/jobs/');
    expect(init.method).toBe('POST');
    expect(init.body).toBe('{"title":"X"}');
    expect(headers.get('Authorization')).toBe('Bearer abc');
    expect(headers.get('Content-Type')).toBe('application/json');
  });

  it('não define Content-Type em FormData (o navegador põe o boundary)', async () => {
    fetchMock.mockResolvedValue(json({}));
    const form = new FormData();
    form.append('title', 'CV');
    await api.post('/resumes/', form);
    const { init, headers } = lastRequest();
    expect(init.body).toBe(form);
    expect(headers.has('Content-Type')).toBe(false);
  });

  it('serializa query params e ignora undefined', async () => {
    fetchMock.mockResolvedValue(json({}));
    await api.put('/jobs/3', undefined, { params: { is_active: 0, x: undefined } });
    expect(lastRequest().url.search).toBe('?is_active=0');
  });

  it('erro da API vira ApiError com o detail', async () => {
    fetchMock.mockResolvedValue(json({ detail: 'Already applied' }, 400));
    await expect(api.get('/x')).rejects.toMatchObject({ status: 400, detail: 'Already applied' });
  });

  it('falha de rede vira ApiError com status 0', async () => {
    fetchMock.mockRejectedValue(new TypeError('fetch failed'));
    const error = await api.get('/x').catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).isNetworkError).toBe(true);
  });

  it('401 com token salvo limpa a sessão e chama o handler', async () => {
    tokenStore.set('velho');
    const handler = vi.fn();
    setUnauthorizedHandler(handler);
    fetchMock.mockResolvedValue(json({ detail: 'Invalid authentication credentials' }, 401));
    await expect(api.get('/auth/me')).rejects.toBeInstanceOf(ApiError);
    expect(tokenStore.get()).toBeNull();
    expect(handler).toHaveBeenCalledOnce();
  });

  it('401 do login (skipUnauthorizedHandler) não derruba a sessão', async () => {
    tokenStore.set('valido');
    const handler = vi.fn();
    setUnauthorizedHandler(handler);
    fetchMock.mockResolvedValue(json({ detail: 'Incorrect username or password' }, 401));
    await expect(api.post('/auth/login', {}, { skipUnauthorizedHandler: true })).rejects.toBeInstanceOf(ApiError);
    expect(handler).not.toHaveBeenCalled();
    expect(tokenStore.get()).toBe('valido');
  });
});

describe('erros', () => {
  it('detailFromBody: string, lista (formato padrão do FastAPI) e fallback', () => {
    expect(detailFromBody({ detail: 'oi' }, 'x')).toBe('oi');
    expect(detailFromBody({ detail: [{ msg: 'a' }, { msg: 'b' }] }, 'x')).toBe('a; b');
    expect(detailFromBody(null, 'fallback')).toBe('fallback');
    expect(detailFromBody({ detail: '' }, 'fallback')).toBe('fallback');
  });

  it('getErrorMessage prioriza o detail da API', () => {
    expect(getErrorMessage(new ApiError(403, 'Not authorized'), 'x')).toBe('Not authorized');
    expect(getErrorMessage(new Error('boom'), 'x')).toBe('boom');
    expect(getErrorMessage('???', 'padrão')).toBe('padrão');
  });
});
