import { HttpErrorResponse } from '@angular/common/http';

/** Mensagem enviada pelo backend, mesmo quando o corpo chega como texto. */
export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    try {
      const body = typeof error.error === 'string' ? JSON.parse(error.error) : error.error;
      if (typeof body?.message === 'string') {
        return body.message;
      }
    } catch {
      // resposta que não é JSON (proxy fora do ar, por exemplo)
    }
  }
  return 'Não foi possível falar com o servidor. Tente novamente.';
}
