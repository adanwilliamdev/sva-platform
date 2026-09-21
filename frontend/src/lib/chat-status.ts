import { useSyncExternalStore } from 'react';

export type ChatStatus = 'idle' | 'connecting' | 'open' | 'closed';

let status: ChatStatus = 'idle';
const listeners = new Set<() => void>();

export function setChatStatus(next: ChatStatus): void {
  if (status === next) return;
  status = next;
  listeners.forEach((listener) => listener());
}

function subscribe(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

/** Estado da conexão WebSocket do chat (útil para cair em polling quando estiver fora do ar). */
export function useChatStatus(): ChatStatus {
  return useSyncExternalStore(subscribe, () => status, () => 'idle');
}
