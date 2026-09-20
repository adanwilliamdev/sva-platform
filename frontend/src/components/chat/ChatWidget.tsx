'use client';

import { Maximize2, MessageCircle, Minimize2, Send, X } from 'lucide-react';
import { useCallback, useEffect, useRef, useState, type KeyboardEvent } from 'react';
import { useAuth } from '@/context/AuthContext';
import { getStoredToken } from '@/services/api';
import { chatAPI, chatService } from '@/services/chat';
import type { Conversation, Message } from '@/types';

const POLLING_INTERVAL_MS = 15000;

export default function ChatWidget() {
  const { user, isRecruiter } = useAuth();
  const [isOpen, setIsOpen] = useState(false);
  const [isMinimized, setIsMinimized] = useState(false);
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [messages, setMessages] = useState<Message[]>([]);
  const [newMessage, setNewMessage] = useState('');
  const [loading, setLoading] = useState(false);
  const messagesEndRef = useRef<HTMLDivElement>(null);

  const userId = user?.id;

  const scrollToBottom = () => {
    setTimeout(() => messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' }), 100);
  };

  const loadConversations = useCallback(async () => {
    try {
      const { data } = await chatAPI.getConversations();
      setConversations(data);
      setSelectedId((current) => current ?? data[0]?.id ?? null);
      return data;
    } catch (error) {
      console.error('Erro ao carregar conversas:', error);
      setConversations([]);
      return [];
    }
  }, []);

  const loadMessages = useCallback(async (conversationId: number, showSpinner = true) => {
    if (showSpinner) setLoading(true);
    try {
      const { data } = await chatAPI.getMessages(conversationId);
      // Só troca a lista se houver novidade (evita re-render e rolagem à toa no polling)
      setMessages((prev) => (showSpinner || data.length !== prev.length ? data : prev));
    } catch (error) {
      console.error('Erro ao carregar mensagens:', error);
      if (showSpinner) setMessages([]);
    } finally {
      if (showSpinner) setLoading(false);
    }
  }, []);

  // Conexão em tempo real: abre ao logar, fecha ao sair
  useEffect(() => {
    const token = getStoredToken();
    if (!userId || !token) return;

    chatService.connect(token);
    void loadConversations().then((list) => list.forEach((c) => chatService.joinConversation(c.id)));

    return () => {
      chatService.disconnect();
      setConversations([]);
      setSelectedId(null);
      setMessages([]);
      setIsOpen(false);
    };
  }, [userId, loadConversations]);

  // Ao abrir a conversa, entra na sala e carrega o histórico (a API marca como lidas)
  useEffect(() => {
    if (!isOpen || selectedId === null) return;
    chatService.joinConversation(selectedId);
    void loadMessages(selectedId).then(() => loadConversations());
  }, [isOpen, selectedId, loadMessages, loadConversations]);

  // Mensagem nova em tempo real: atualiza a lista (não lidas) e, se for a conversa aberta, o histórico
  useEffect(() => {
    return chatService.onNewMessage((incoming) => {
      void loadConversations();
      if (isOpen && incoming.conversation_id === selectedId) {
        void loadMessages(selectedId, false).then(scrollToBottom);
      }
    });
  }, [isOpen, selectedId, loadConversations, loadMessages]);

  // Polling de segurança (reconexões/rede instável) apenas com o chat aberto
  useEffect(() => {
    if (!isOpen || selectedId === null) return;
    const timer = setInterval(() => {
      void loadMessages(selectedId, false);
      void loadConversations();
    }, POLLING_INTERVAL_MS);
    return () => clearInterval(timer);
  }, [isOpen, selectedId, loadMessages, loadConversations]);

  useEffect(scrollToBottom, [messages]);

  const sendMessage = async () => {
    const text = newMessage.trim();
    if (!text || selectedId === null || !user) return;

    setNewMessage('');
    const temp: Message = {
      id: -Date.now(), // id negativo: não colide com os da API
      conversation_id: selectedId,
      sender_id: user.id,
      sender_name: user.full_name,
      message: text,
      created_at: new Date().toISOString(),
      is_read: false,
    };
    setMessages((prev) => [...prev, temp]);

    try {
      await chatAPI.sendMessage(selectedId, text);
      await loadMessages(selectedId, false);
      void loadConversations();
    } catch (error) {
      console.error('❌ Erro ao enviar mensagem:', error);
      setMessages((prev) => prev.filter((m) => m.id !== temp.id));
      setNewMessage(text);
    }
  };

  const handleKeyDown = (e: KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      void sendMessage();
    }
  };

  if (!user) return null;

  const unreadCount = conversations.reduce((acc, c) => acc + (c.unread_count || 0), 0);

  if (!isOpen) {
    return (
      <button
        onClick={() => setIsOpen(true)}
        aria-label="Abrir mensagens"
        className="fixed bottom-6 right-6 w-14 h-14 bg-gradient-to-r from-blue-600 to-[#B5533C] text-white rounded-full shadow-lg hover:shadow-xl transition-all duration-300 flex items-center justify-center z-50 group hover:scale-110"
      >
        <MessageCircle className="w-6 h-6 group-hover:scale-110 transition" />
        {unreadCount > 0 && (
          <span className="absolute -top-1 -right-1 w-5 h-5 bg-red-500 text-white text-xs rounded-full flex items-center justify-center animate-pulse">
            {unreadCount}
          </span>
        )}
      </button>
    );
  }

  return (
    <div className="fixed bottom-6 right-6 w-[400px] max-w-[calc(100vw-2rem)] bg-[#16141B] rounded shadow-2xl border border-slate-200 z-50 overflow-hidden">
      <div className="bg-gradient-to-r from-blue-600 to-[#B5533C] px-4 py-3 flex justify-between items-center">
        <div className="flex items-center gap-2">
          <MessageCircle className="w-5 h-5 text-white" />
          <span className="text-white font-semibold">Mensagens</span>
          {unreadCount > 0 && <span className="bg-[#16141B]/20 text-white text-xs px-2 py-0.5 rounded-full">{unreadCount}</span>}
        </div>
        <div className="flex gap-2">
          <button onClick={() => setIsMinimized(!isMinimized)} aria-label={isMinimized ? 'Expandir' : 'Minimizar'} className="text-white/80 hover:text-white">
            {isMinimized ? <Maximize2 className="w-4 h-4" /> : <Minimize2 className="w-4 h-4" />}
          </button>
          <button onClick={() => setIsOpen(false)} aria-label="Fechar" className="text-white/80 hover:text-white">
            <X className="w-5 h-5" />
          </button>
        </div>
      </div>

      {!isMinimized && (
        <>
          <div className="border-b border-slate-200 max-h-48 overflow-y-auto">
            {conversations.length > 0 ? (
              conversations.map((conv) => (
                <div
                  key={conv.id}
                  onClick={() => setSelectedId(conv.id)}
                  className={`p-3 cursor-pointer hover:bg-slate-50 transition ${selectedId === conv.id ? 'bg-blue-50' : ''}`}
                >
                  <div className="flex justify-between items-start">
                    <div>
                      <p className="font-medium text-slate-900 text-sm">{isRecruiter ? conv.candidate_name : conv.job_title}</p>
                      <p className="text-xs text-slate-500 mt-0.5 line-clamp-1">{conv.last_message || 'Nenhuma mensagem'}</p>
                    </div>
                    {conv.unread_count > 0 && (
                      <span className="bg-blue-600 text-white text-xs rounded-full w-5 h-5 flex items-center justify-center">{conv.unread_count}</span>
                    )}
                  </div>
                </div>
              ))
            ) : (
              <div className="p-6 text-center">
                <MessageCircle className="w-12 h-12 text-slate-300 mx-auto mb-3" />
                <p className="text-slate-500 text-sm">Nenhuma conversa ainda</p>
                <p className="text-slate-400 text-xs mt-1">
                  {isRecruiter ? 'Clique em "Chat" na página de candidaturas para iniciar uma conversa' : 'Aguardando contato do recrutador'}
                </p>
              </div>
            )}
          </div>

          {selectedId !== null && (
            <>
              <div className="h-80 overflow-y-auto p-4 bg-slate-50">
                {loading ? (
                  <div className="flex justify-center items-center h-full">
                    <div className="animate-spin rounded-full h-6 w-6 border-b-2 border-blue-600" />
                  </div>
                ) : (
                  <div className="space-y-3">
                    {messages.map((msg) => {
                      const isMine = msg.sender_id === user.id;
                      return (
                        <div key={msg.id} className={`flex ${isMine ? 'justify-end' : 'justify-start'}`}>
                          <div
                            className={`max-w-[70%] px-4 py-2.5 rounded ${
                              isMine ? 'bg-gradient-to-r from-blue-600 to-[#B5533C] text-white' : 'bg-[#16141B] border border-slate-200 text-slate-900'
                            }`}
                          >
                            <p className="text-sm break-words">{msg.message}</p>
                            <p className="text-xs opacity-70 mt-1">{new Date(msg.created_at).toLocaleTimeString('pt-BR')}</p>
                          </div>
                        </div>
                      );
                    })}
                    <div ref={messagesEndRef} />
                  </div>
                )}
              </div>

              <div className="p-3 border-t border-slate-200 flex gap-2 bg-[#16141B]">
                <textarea
                  value={newMessage}
                  onChange={(e) => setNewMessage(e.target.value)}
                  onKeyDown={handleKeyDown}
                  placeholder="Digite sua mensagem..."
                  className="flex-1 px-3 py-2 border border-slate-200 rounded focus:outline-none focus:ring-2 focus:ring-blue-500 resize-none text-sm"
                  rows={1}
                />
                <button
                  onClick={() => void sendMessage()}
                  disabled={!newMessage.trim()}
                  aria-label="Enviar"
                  className="p-2 bg-blue-600 text-white rounded hover:bg-blue-700 transition disabled:opacity-50"
                >
                  <Send className="w-5 h-5" />
                </button>
              </div>
            </>
          )}
        </>
      )}
    </div>
  );
}
