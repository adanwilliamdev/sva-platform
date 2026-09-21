import { api } from '@/lib/api-client';
import type { RegisterData, User } from '@/types';

export const authKeys = { me: ['auth', 'me'] as const };

export const authApi = {
  register: (data: RegisterData) => api.post<User>('/auth/register', data),
  // Senha errada devolve 401: isso não é "sessão expirada", então não aciona o redirecionamento global.
  login: (username: string, password: string) =>
    api.post<{ access_token: string; token_type: string }>('/auth/login', { username, password }, { skipUnauthorizedHandler: true }),
  me: () => api.get<User>('/auth/me'),
};
