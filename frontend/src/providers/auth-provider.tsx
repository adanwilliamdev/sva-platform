'use client';

import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useRouter } from 'next/navigation';
import { createContext, useCallback, useContext, useEffect, useMemo, useSyncExternalStore, type ReactNode } from 'react';
import { toast } from 'sonner';

import { authApi, authKeys } from '@/api/auth';
import { setUnauthorizedHandler } from '@/lib/api-client';
import { tokenStore } from '@/lib/token';
import type { RegisterData, User } from '@/types';

interface AuthContextValue {
  user: User | null;
  /** true até sabermos se há sessão (hidratação + verificação do token). */
  loading: boolean;
  isAuthenticated: boolean;
  isRecruiter: boolean;
  isCandidate: boolean;
  login: (username: string, password: string) => Promise<User>;
  register: (data: RegisterData) => Promise<User>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth precisa estar dentro de <AuthProvider>');
  return context;
}

const noopSubscribe = () => () => undefined;

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const router = useRouter();

  const token = useSyncExternalStore(tokenStore.subscribe, tokenStore.get, () => null);
  // No servidor (e na 1ª renderização do cliente) o localStorage é inacessível: só depois de
  // hidratar sabemos se existe token — sem isso a guarda de rotas redirecionaria cedo demais.
  const hydrated = useSyncExternalStore(noopSubscribe, () => true, () => false);

  const meQuery = useQuery({
    queryKey: authKeys.me,
    queryFn: authApi.me,
    enabled: token !== null,
    staleTime: 5 * 60_000,
    retry: false,
  });

  // API respondeu 401 com token salvo → sessão expirou.
  useEffect(() => {
    setUnauthorizedHandler(() => {
      queryClient.clear();
      toast.error('Sua sessão expirou. Entre novamente.', { id: 'session-expired' });
      router.replace('/login');
    });
    return () => setUnauthorizedHandler(null);
  }, [queryClient, router]);

  const login = useCallback(
    async (username: string, password: string) => {
      const { access_token } = await authApi.login(username, password);
      tokenStore.set(access_token);
      try {
        return await queryClient.fetchQuery({ queryKey: authKeys.me, queryFn: authApi.me, staleTime: 0 });
      } catch (error) {
        tokenStore.clear();
        throw error;
      }
    },
    [queryClient],
  );

  const register = useCallback((data: RegisterData) => authApi.register(data), []);

  const logout = useCallback(() => {
    tokenStore.clear();
    queryClient.clear();
  }, [queryClient]);

  const user = token !== null ? (meQuery.data ?? null) : null;

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      loading: !hydrated || (token !== null && meQuery.isPending),
      isAuthenticated: user !== null,
      isRecruiter: user?.user_type === 'recruiter',
      isCandidate: user?.user_type === 'candidate',
      login,
      register,
      logout,
    }),
    [user, hydrated, token, meQuery.isPending, login, register, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
