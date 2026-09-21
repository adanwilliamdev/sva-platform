import { API_URL } from '@/lib/env';
import { ApiError, detailFromBody } from '@/lib/errors';
import { tokenStore } from '@/lib/token';

const TIMEOUT_MS = 30_000;

type Params = Record<string, string | number | boolean | null | undefined>;

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE';
  /** Objeto (enviado como JSON) ou FormData (multipart). */
  body?: unknown;
  params?: Params;
  signal?: AbortSignal;
  /** Não tratar 401 como "sessão expirada" (ex.: login com senha errada). */
  skipUnauthorizedHandler?: boolean;
}

let unauthorizedHandler: (() => void) | null = null;

/** Registra o que fazer quando a API responde 401 com um token salvo (ex.: ir para /login). */
export function setUnauthorizedHandler(handler: (() => void) | null): void {
  unauthorizedHandler = handler;
}

const NETWORK_MESSAGE = 'Não foi possível conectar ao servidor. Verifique sua conexão.';

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, params, signal, skipUnauthorizedHandler = false } = options;

  const url = new URL(`${API_URL}${path}`);
  for (const [key, value] of Object.entries(params ?? {})) {
    if (value !== undefined && value !== null) url.searchParams.set(key, String(value));
  }

  const headers = new Headers({ Accept: 'application/json' });
  const token = tokenStore.get();
  if (token) headers.set('Authorization', `Bearer ${token}`);

  let payload: BodyInit | undefined;
  if (body instanceof FormData) {
    payload = body; // o navegador define o Content-Type com o boundary
  } else if (body !== undefined) {
    headers.set('Content-Type', 'application/json');
    payload = JSON.stringify(body);
  }

  const timeout = AbortSignal.timeout(TIMEOUT_MS);
  let response: Response;
  try {
    response = await fetch(url, {
      method,
      headers,
      body: payload,
      signal: signal ? AbortSignal.any([signal, timeout]) : timeout,
    });
  } catch (error) {
    if (signal?.aborted) throw error; // cancelamento pedido por quem chamou (ex.: TanStack Query)
    throw new ApiError(0, NETWORK_MESSAGE);
  }

  if (!response.ok) {
    const body: unknown = await response.json().catch(() => null);
    if (response.status === 401 && token && !skipUnauthorizedHandler) {
      tokenStore.clear();
      unauthorizedHandler?.();
    }
    throw new ApiError(response.status, detailFromBody(body, `Erro ${response.status}`));
  }

  if (response.status === 204) return undefined as T;
  return (await response.json()) as T;
}

export const api = {
  get: <T>(path: string, options?: Pick<RequestOptions, 'params' | 'signal'>) => request<T>(path, options),
  post: <T>(path: string, body?: unknown, options?: Pick<RequestOptions, 'skipUnauthorizedHandler'>) =>
    request<T>(path, { method: 'POST', body, ...options }),
  put: <T>(path: string, body?: unknown, options?: Pick<RequestOptions, 'params'>) =>
    request<T>(path, { method: 'PUT', body, ...options }),
  delete: <T>(path: string) => request<T>(path, { method: 'DELETE' }),
};
