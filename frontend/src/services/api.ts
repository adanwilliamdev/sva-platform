import axios from 'axios';
import { toast } from 'react-toastify';

/** URL da API. Definida em NEXT_PUBLIC_API_URL (embutida no build); padrão: http://localhost:8000 */
export const API_URL = (process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8000').replace(/\/$/, '');

export const TOKEN_KEY = 'token';

export const getStoredToken = (): string | null =>
  typeof window === 'undefined' ? null : window.localStorage.getItem(TOKEN_KEY);

const api = axios.create({
  baseURL: API_URL,
  // Sem Content-Type fixo: o axios usa JSON para objetos e multipart (com boundary) para FormData
  timeout: 30000, // 30s (upload de currículos)
});

api.interceptors.request.use((config) => {
  const token = getStoredToken();
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    if (!axios.isAxiosError(error)) return Promise.reject(error);

    const status = error.response?.status;

    if (status === 401) {
      // Token expirado/inválido: limpa a sessão e manda para o login (exceto se já estiver nele)
      window.localStorage.removeItem(TOKEN_KEY);
      if (!window.location.pathname.startsWith('/login')) window.location.href = '/login';
    } else if (status === 403) {
      toast.error('Você não tem permissão para realizar esta ação.');
    } else if (status !== undefined && status >= 500) {
      toast.error('Ocorreu um erro no servidor. Tente novamente mais tarde.');
    } else if (error.code === 'ECONNABORTED') {
      toast.error('A requisição demorou muito tempo. Tente novamente.');
    } else if (!error.response) {
      toast.error('Erro de conexão com o servidor. Verifique sua internet.');
    }

    return Promise.reject(error);
  },
);

export default api;
