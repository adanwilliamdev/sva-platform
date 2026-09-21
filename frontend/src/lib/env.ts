/**
 * Variáveis públicas (NEXT_PUBLIC_*) são embutidas no bundle em tempo de build.
 * Usamos `||` (e não `??`) porque um build-arg do Docker não preenchido chega como string vazia.
 */
export const API_URL = (process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8000').replace(/\/+$/, '');

/** WebSocket do chat: explícito ou derivado da API (http→ws, https→wss) + "/ws". */
export const WS_URL = process.env.NEXT_PUBLIC_WS_URL || `${API_URL.replace(/^http/, 'ws')}/ws`;
