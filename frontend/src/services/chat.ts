import { io, type Socket } from 'socket.io-client';
import type { Conversation, Message } from '@/types';
import api, { API_URL } from './api';

type MessageListener = (message: Message & { conversation_id: number }) => void;

/** Cliente Socket.IO do chat em tempo real (autenticado com o JWT). */
class ChatService {
  private socket: Socket | null = null;
  private listeners = new Set<MessageListener>();
  private rooms = new Set<number>();

  connect(token: string): Socket {
    if (this.socket) return this.socket;

    this.socket = io(API_URL, {
      path: '/socket.io/',
      transports: ['websocket'],
      auth: { token },
    });
    // Ao (re)conectar, as salas se perdem no servidor: entra de novo em todas
    this.socket.on('connect', () => {
      this.rooms.forEach((id) => this.socket?.emit('join_room', { conversation_id: id }));
    });
    this.socket.on('new_message', (data: Message & { conversation_id: number }) => {
      this.listeners.forEach((listener) => listener(data));
    });
    return this.socket;
  }

  disconnect(): void {
    this.socket?.disconnect();
    this.socket = null;
    this.rooms.clear();
  }

  /** Entra na sala da conversa (e volta a entrar sozinho após reconexões). */
  joinConversation(conversationId: number): void {
    this.rooms.add(conversationId);
    if (this.socket?.connected) this.socket.emit('join_room', { conversation_id: conversationId });
  }

  onNewMessage(listener: MessageListener): () => void {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  }
}

export const chatService = new ChatService();

export const chatAPI = {
  /** Sem candidateId, a API usa o primeiro candidato da vaga. */
  startConversation: (jobId: number, candidateId?: number) =>
    api.post<{ conversation_id: number; message: string }>(
      `/chat/conversations/${jobId}/start`,
      candidateId ? { candidate_id: candidateId } : {},
    ),
  getConversations: () => api.get<Conversation[]>('/chat/conversations'),
  getMessages: (conversationId: number) => api.get<Message[]>(`/chat/conversations/${conversationId}/messages`),
  sendMessage: (conversationId: number, message: string) =>
    api.post<Message>(`/chat/conversations/${conversationId}/messages`, { message }),
};
