'use client';

import { QueryClientProvider } from '@tanstack/react-query';
import { useState, type ReactNode } from 'react';

import { ChatWidget } from '@/components/chat/chat-widget';
import { Navbar } from '@/components/layout/navbar';
import { Toaster } from '@/components/ui/sonner';
import { makeQueryClient } from '@/lib/query-client';
import { AuthProvider } from '@/providers/auth-provider';
import { ChatSocketProvider } from '@/providers/chat-socket-provider';

export function Providers({ children }: { children: ReactNode }) {
  // useState (e não uma constante de módulo): cada aba/requisição SSR recebe o seu próprio cache.
  const [queryClient] = useState(makeQueryClient);

  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <ChatSocketProvider>
          <div className="min-h-screen">
            <Navbar />
            {children}
            <ChatWidget />
          </div>
        </ChatSocketProvider>
      </AuthProvider>
      <Toaster />
    </QueryClientProvider>
  );
}
