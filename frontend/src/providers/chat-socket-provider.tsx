'use client';

import { useQueryClient } from '@tanstack/react-query';
import { useEffect, type ReactNode } from 'react';

import { authKeys } from '@/api/auth';
import { chatKeys } from '@/api/chat';
import { ChatSocket, type NewMessageEvent } from '@/lib/chat-socket';
import { setChatStatus } from '@/lib/chat-status';
import { WS_URL } from '@/lib/env';
import { tokenStore } from '@/lib/token';
import { useAuth } from '@/providers/auth-provider';

/**
 * Mantém UMA conexão WebSocket enquanto houver usuário logado e traduz os eventos do servidor em
 * invalidações do cache do TanStack Query — os componentes só usam `useConversations`/`useMessages`.
 */
export function ChatSocketProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const userId = useAuth().user?.id;

  useEffect(() => {
    if (userId === undefined) return;

    const handleMessage = async (event: NewMessageEvent) => {
      // 1º as mensagens: se a conversa está aberta, o GET as marca como lidas...
      await queryClient.invalidateQueries({ queryKey: chatKeys.messages(event.conversation_id) });
      // ...e só então a lista, para o contador de não lidas já sair correto.
      void queryClient.invalidateQueries({ queryKey: chatKeys.conversations });
    };

    const socket = new ChatSocket({
      url: WS_URL,
      getToken: tokenStore.get,
      onStatus: setChatStatus,
      onMessage: (event) => void handleMessage(event),
      // Ao (re)conectar, busca o que chegou enquanto estávamos offline.
      onReady: () => void queryClient.invalidateQueries({ queryKey: chatKeys.all }),
      // Token recusado: revalida a sessão (a API responde 401 e o tratamento global faz o logout).
      onUnauthorized: () => void queryClient.invalidateQueries({ queryKey: authKeys.me }),
    });
    socket.start();

    return () => socket.stop();
  }, [userId, queryClient]);

  return children;
}
