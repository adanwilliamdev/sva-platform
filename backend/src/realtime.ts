import type { Server } from 'socket.io';

export interface NewMessagePayload {
  id: number;
  conversation_id: number;
  sender_id: number;
  sender_name: string;
  message: string;
  created_at: string;
  is_read: boolean;
}

let io: Server | null = null;

/** Registrado pelo server.ts quando o Socket.IO sobe; nos testes de API fica nulo (no-op). */
export const setIo = (server: Server | null): void => {
  io = server;
};

/** Notifica em tempo real todos os participantes da sala (uma sala por conversa). */
export function emitNewMessage(payload: NewMessagePayload): void {
  io?.to(String(payload.conversation_id)).emit('new_message', payload);
}
