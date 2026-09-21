export class ApiError extends Error {
  /** 0 = falha de rede/timeout (não houve resposta do servidor). */
  readonly status: number;
  readonly detail: string;

  constructor(status: number, detail: string) {
    super(detail);
    this.name = 'ApiError';
    this.status = status;
    this.detail = detail;
  }

  get isNetworkError(): boolean {
    return this.status === 0;
  }
}

/** Extrai uma mensagem amigável de qualquer erro (a API responde `{ "detail": "..." }`). */
export function getErrorMessage(error: unknown, fallback = 'Ocorreu um erro inesperado.'): string {
  if (error instanceof ApiError) return error.detail || fallback;
  if (error instanceof Error && error.message) return error.message;
  return fallback;
}

/** Converte o corpo de erro da API em texto: `detail` pode ser string ou lista (formato padrão do FastAPI). */
export function detailFromBody(body: unknown, fallback: string): string {
  if (body && typeof body === 'object' && 'detail' in body) {
    const { detail } = body as { detail: unknown };
    if (typeof detail === 'string' && detail) return detail;
    if (Array.isArray(detail)) {
      const messages = detail
        .map((item) => (item && typeof item === 'object' && 'msg' in item ? String((item as { msg: unknown }).msg) : null))
        .filter(Boolean);
      if (messages.length) return messages.join('; ');
    }
  }
  return fallback;
}
