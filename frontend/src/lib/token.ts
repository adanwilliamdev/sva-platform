/**
 * Armazenamento do JWT no localStorage, observável (compatível com `useSyncExternalStore`).
 *
 * Trade-off conhecido: localStorage fica exposto a XSS. Cookies httpOnly + BFF seriam mais
 * seguros, mas exigem mudar o modelo de autenticação da API — fora do escopo desta migração.
 */
const KEY = 'token';
const listeners = new Set<() => void>();

function emit() {
  listeners.forEach((listener) => listener());
}

export const tokenStore = {
  get(): string | null {
    try {
      return localStorage.getItem(KEY);
    } catch {
      return null; // SSR, modo privado restrito, etc.
    }
  },
  set(token: string): void {
    try {
      localStorage.setItem(KEY, token);
    } catch {
      /* sem storage: a sessão só vale até recarregar a página */
    }
    emit();
  },
  clear(): void {
    try {
      localStorage.removeItem(KEY);
    } catch {
      /* noop */
    }
    emit();
  },
  subscribe(listener: () => void): () => void {
    listeners.add(listener);
    // Mantém abas sincronizadas (login/logout em outra aba).
    const onStorage = (event: StorageEvent) => {
      if (event.key === KEY || event.key === null) listener();
    };
    window.addEventListener('storage', onStorage);
    return () => {
      listeners.delete(listener);
      window.removeEventListener('storage', onStorage);
    };
  },
};
