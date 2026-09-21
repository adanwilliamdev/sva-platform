import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';

import { useChatStatus } from '@/lib/chat-status';
import { api } from '@/lib/api-client';
import type { Conversation, Message } from '@/types';

export const chatKeys = {
  all: ['chat'] as const,
  conversations: ['chat', 'conversations'] as const,
  messages: (conversationId: number) => ['chat', 'messages', conversationId] as const,
};

const FALLBACK_POLL_MS = 15_000;

/**
 * Conversas do usuário. Com o WebSocket conectado, as atualizações chegam por push; se ele estiver
 * fora do ar (proxy que bloqueia WS, queda de rede), volta a consultar a cada 15 s.
 */
export function useConversations(enabled = true) {
  const connected = useChatStatus() === 'open';
  return useQuery({
    queryKey: chatKeys.conversations,
    queryFn: ({ signal }) => api.get<Conversation[]>('/chat/conversations', { signal }),
    enabled,
    refetchInterval: enabled && !connected ? FALLBACK_POLL_MS : false,
    meta: { errorMessage: 'Erro ao carregar conversas' },
  });
}

/** Abrir a conversa marca as mensagens recebidas como lidas (efeito colateral do GET, no backend). */
export function useMessages(conversationId: number | null) {
  const queryClient = useQueryClient();
  const connected = useChatStatus() === 'open';
  return useQuery({
    queryKey: chatKeys.messages(conversationId ?? 0),
    queryFn: async ({ signal }) => {
      const messages = await api.get<Message[]>(`/chat/conversations/${conversationId}/messages`, { signal });
      // O servidor acabou de marcar as mensagens recebidas como lidas: atualiza os contadores.
      void queryClient.invalidateQueries({ queryKey: chatKeys.conversations });
      return messages;
    },
    enabled: conversationId !== null,
    refetchInterval: conversationId !== null && !connected ? FALLBACK_POLL_MS : false,
    meta: { errorMessage: 'Erro ao carregar mensagens' },
  });
}

export function useStartConversation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ jobId, candidateId }: { jobId: number; candidateId?: number }) =>
      api.post<{ conversation_id: number; message: string }>(
        `/chat/conversations/${jobId}/start`,
        candidateId ? { candidate_id: candidateId } : {},
      ),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: chatKeys.conversations }),
    meta: { errorMessage: 'Erro ao iniciar conversa' },
  });
}

/** Envio com atualização otimista: a mensagem aparece na hora e é reconciliada com a resposta do servidor. */
export function useSendMessage(currentUserId: number | undefined) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ conversationId, message }: { conversationId: number; message: string }) =>
      api.post<Message>(`/chat/conversations/${conversationId}/messages`, { message }),
    onMutate: async ({ conversationId, message }) => {
      const key = chatKeys.messages(conversationId);
      await queryClient.cancelQueries({ queryKey: key });
      const previous = queryClient.getQueryData<Message[]>(key);
      const optimistic: Message = {
        id: -Date.now(), // id negativo: nunca colide com ids reais
        conversation_id: conversationId,
        sender_id: currentUserId ?? 0,
        message,
        is_read: false,
        created_at: new Date().toISOString(),
      };
      queryClient.setQueryData<Message[]>(key, (old) => [...(old ?? []), optimistic]);
      return { previous, key };
    },
    onError: (_error, _variables, context) => {
      if (context) queryClient.setQueryData(context.key, context.previous);
    },
    onSettled: (_data, _error, { conversationId }) => {
      void queryClient.invalidateQueries({ queryKey: chatKeys.messages(conversationId) });
      void queryClient.invalidateQueries({ queryKey: chatKeys.conversations });
    },
    meta: { errorMessage: 'Erro ao enviar mensagem' },
  });
}
