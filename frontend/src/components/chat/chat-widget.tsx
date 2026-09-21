'use client';

import { Loader2, Maximize2, MessageCircle, Minimize2, Send, WifiOff, X } from 'lucide-react';
import { useEffect, useRef, useState, type KeyboardEvent } from 'react';

import { useConversations, useMessages, useSendMessage } from '@/api/chat';
import { Button } from '@/components/ui/button';
import { ScrollArea } from '@/components/ui/scroll-area';
import { Textarea } from '@/components/ui/textarea';
import { useChatStatus } from '@/lib/chat-status';
import { formatTime } from '@/lib/format';
import { cn } from '@/lib/utils';
import { useAuth } from '@/providers/auth-provider';
import type { User } from '@/types';

/** Chat flutuante. Só existe com usuário logado; `key` reinicia o estado ao trocar de conta. */
export function ChatWidget() {
  const { user } = useAuth();
  return user ? <ChatPanel key={user.id} user={user} /> : null;
}

function ChatPanel({ user }: { user: User }) {
  const isRecruiter = user.user_type === 'recruiter';
  const [isOpen, setIsOpen] = useState(false);
  const [isMinimized, setIsMinimized] = useState(false);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [draft, setDraft] = useState('');
  const endRef = useRef<HTMLDivElement>(null);

  const status = useChatStatus();
  const { data: conversations = [] } = useConversations();
  // Sem seleção explícita, abre a conversa mais recente (a API ordena por atividade).
  const activeId = selectedId ?? conversations[0]?.id ?? null;

  const messagesQuery = useMessages(isOpen ? activeId : null);
  const messages = messagesQuery.data ?? [];
  const sendMessage = useSendMessage(user.id);

  const unreadCount = conversations.reduce((total, conversation) => total + conversation.unread_count, 0);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages.length, activeId, isOpen, isMinimized]);

  const submit = () => {
    const text = draft.trim();
    if (!text || activeId === null) return;
    setDraft('');
    sendMessage.mutate({ conversationId: activeId, message: text }, { onError: () => setDraft(text) });
  };

  const onKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      submit();
    }
  };

  if (!isOpen) {
    return (
      <button
        type="button"
        onClick={() => setIsOpen(true)}
        aria-label={unreadCount > 0 ? `Abrir mensagens (${unreadCount} não lidas)` : 'Abrir mensagens'}
        className="group fixed right-6 bottom-6 z-50 flex size-14 items-center justify-center rounded-full bg-brand text-primary-foreground shadow-lg transition-all duration-300 hover:scale-110 hover:shadow-xl"
      >
        <MessageCircle className="size-6 transition group-hover:scale-110" aria-hidden />
        {unreadCount > 0 && (
          <span className="absolute -top-1 -right-1 flex size-5 animate-pulse items-center justify-center rounded-full bg-destructive text-xs font-bold text-white">
            {unreadCount}
          </span>
        )}
      </button>
    );
  }

  return (
    <section
      aria-label="Mensagens"
      className="fixed right-6 bottom-6 z-50 w-[400px] max-w-[calc(100vw-2rem)] overflow-hidden rounded-md border bg-card shadow-2xl"
    >
      <header className="flex items-center justify-between bg-brand px-4 py-3 text-primary-foreground">
        <div className="flex items-center gap-2">
          <MessageCircle className="size-5" aria-hidden />
          <span className="font-semibold">Mensagens</span>
          {unreadCount > 0 && <span className="rounded-full bg-black/20 px-2 py-0.5 text-xs">{unreadCount}</span>}
          {status !== 'open' && (
            <span title="Sem conexão em tempo real: atualizando periodicamente" className="flex items-center gap-1 text-xs opacity-80">
              <WifiOff className="size-3.5" aria-hidden />
              <span className="sr-only">Sem conexão em tempo real</span>
            </span>
          )}
        </div>
        <div className="flex gap-2">
          <button type="button" onClick={() => setIsMinimized((v) => !v)} aria-label={isMinimized ? 'Expandir' : 'Minimizar'} className="opacity-80 hover:opacity-100">
            {isMinimized ? <Maximize2 className="size-4" /> : <Minimize2 className="size-4" />}
          </button>
          <button type="button" onClick={() => setIsOpen(false)} aria-label="Fechar" className="opacity-80 hover:opacity-100">
            <X className="size-5" />
          </button>
        </div>
      </header>

      {!isMinimized && (
        <>
          <div className="max-h-48 overflow-y-auto border-b">
            {conversations.length > 0 ? (
              conversations.map((conversation) => (
                <button
                  key={conversation.id}
                  type="button"
                  onClick={() => setSelectedId(conversation.id)}
                  aria-current={activeId === conversation.id}
                  className={cn('flex w-full items-start justify-between p-3 text-left transition-colors hover:bg-secondary', activeId === conversation.id && 'bg-accent')}
                >
                  <div className="min-w-0">
                    <p className="text-sm font-medium">{isRecruiter ? conversation.candidate_name : conversation.job_title}</p>
                    <p className="mt-0.5 line-clamp-1 text-xs text-muted-foreground">{conversation.last_message ?? 'Nenhuma mensagem'}</p>
                  </div>
                  {conversation.unread_count > 0 && (
                    <span className="ml-2 flex size-5 shrink-0 items-center justify-center rounded-full bg-primary text-xs font-bold text-primary-foreground">
                      {conversation.unread_count}
                    </span>
                  )}
                </button>
              ))
            ) : (
              <div className="p-6 text-center">
                <MessageCircle className="mx-auto mb-3 size-12 text-input" aria-hidden />
                <p className="text-sm text-muted-foreground">Nenhuma conversa ainda</p>
                <p className="mt-1 text-xs text-subtle">
                  {isRecruiter ? 'Clique em "Chat" na página de candidaturas para iniciar uma conversa' : 'Aguardando contato do recrutador'}
                </p>
              </div>
            )}
          </div>

          {activeId !== null && (
            <>
              <ScrollArea className="h-80 bg-background/40">
                <div className="p-4">
                  {messagesQuery.isPending ? (
                    <div className="flex h-72 items-center justify-center">
                      <Loader2 className="size-6 animate-spin text-primary" aria-label="Carregando mensagens" />
                    </div>
                  ) : (
                    <div className="space-y-3">
                      {messages.map((message) => {
                        const isMine = message.sender_id === user.id;
                        return (
                          <div key={message.id} className={cn('flex', isMine ? 'justify-end' : 'justify-start')}>
                            <div
                              className={cn(
                                'max-w-[70%] rounded-md px-4 py-2.5',
                                isMine ? 'bg-brand text-primary-foreground' : 'border bg-card text-card-foreground',
                              )}
                            >
                              <p className="text-sm break-words whitespace-pre-wrap">{message.message}</p>
                              <p className="mt-1 text-xs opacity-70">{formatTime(message.created_at)}</p>
                            </div>
                          </div>
                        );
                      })}
                      <div ref={endRef} />
                    </div>
                  )}
                </div>
              </ScrollArea>

              <div className="flex gap-2 border-t bg-card p-3">
                <Textarea
                  value={draft}
                  onChange={(event) => setDraft(event.target.value)}
                  onKeyDown={onKeyDown}
                  placeholder="Digite sua mensagem..."
                  aria-label="Mensagem"
                  rows={1}
                  maxLength={5000}
                  className="min-h-10 flex-1 resize-none"
                />
                <Button type="button" size="icon" onClick={submit} disabled={!draft.trim()} aria-label="Enviar" className="size-10">
                  <Send />
                </Button>
              </div>
            </>
          )}
        </>
      )}
    </section>
  );
}
