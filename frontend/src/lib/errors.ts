import axios from 'axios';

/** Extrai a mensagem `detail` devolvida pela API (ou usa o texto padrão). */
export function getErrorMessage(error: unknown, fallback: string): string {
  if (axios.isAxiosError(error)) {
    const detail: unknown = error.response?.data?.detail;
    if (typeof detail === 'string' && detail) return detail;
  }
  return fallback;
}
