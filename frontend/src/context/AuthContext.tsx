'use client';

import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { authAPI } from '@/services/auth';
import { TOKEN_KEY } from '@/services/api';
import type { RegisterData, User } from '@/types';

interface AuthContextValue {
  user: User | null;
  loading: boolean;
  login: (username: string, password: string) => Promise<void>;
  register: (data: RegisterData) => Promise<void>;
  logout: () => void;
  isAuthenticated: boolean;
  isRecruiter: boolean;
  isCandidate: boolean;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export const useAuth = (): AuthContextValue => {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used within AuthProvider');
  return context;
};

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);

  const loadUser = useCallback(async () => {
    try {
      const { data } = await authAPI.getMe();
      setUser(data);
    } catch {
      window.localStorage.removeItem(TOKEN_KEY);
      setUser(null);
    }
  }, []);

  // Restaura a sessão a partir do token salvo
  useEffect(() => {
    const init = async () => {
      if (window.localStorage.getItem(TOKEN_KEY)) await loadUser();
      setLoading(false);
    };
    void init();
  }, [loadUser]);

  const login = useCallback(
    async (username: string, password: string) => {
      const { data } = await authAPI.login(username, password);
      window.localStorage.setItem(TOKEN_KEY, data.access_token);
      await loadUser();
    },
    [loadUser],
  );

  const register = useCallback(async (data: RegisterData) => {
    await authAPI.register(data);
  }, []);

  const logout = useCallback(() => {
    window.localStorage.removeItem(TOKEN_KEY);
    setUser(null);
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      loading,
      login,
      register,
      logout,
      isAuthenticated: !!user,
      isRecruiter: user?.user_type === 'recruiter',
      isCandidate: user?.user_type === 'candidate',
    }),
    [user, loading, login, register, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
