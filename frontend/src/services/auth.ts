import type { RegisterData, User } from '@/types';
import api from './api';

export const authAPI = {
  register: (data: RegisterData) => api.post<User>('/auth/register', data),
  login: (username: string, password: string) =>
    api.post<{ access_token: string; token_type: string }>('/auth/login', { username, password }),
  getMe: () => api.get<User>('/auth/me'),
};
