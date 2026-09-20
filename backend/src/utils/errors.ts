import type { z } from 'zod';

/** Erro HTTP com o mesmo formato de resposta do FastAPI: { "detail": "..." }. */
export class HttpError extends Error {
  constructor(
    public readonly status: number,
    public readonly detail: string,
  ) {
    super(detail);
    this.name = 'HttpError';
  }
}

export const badRequest = (detail: string) => new HttpError(400, detail);
export const unauthorized = (detail = 'Invalid authentication credentials') => new HttpError(401, detail);
export const forbidden = (detail = 'Not authorized') => new HttpError(403, detail);
export const notFound = (detail: string) => new HttpError(404, detail);

/**
 * Valida `data` com o schema zod. Em caso de erro responde 422 com `detail` em
 * string (e não em lista, como o FastAPI) para o frontend poder exibir direto num toast.
 */
export function parse<S extends z.ZodType>(schema: S, data: unknown): z.output<S> {
  const result = schema.safeParse(data);
  if (result.success) return result.data;
  const detail = result.error.issues
    .map((issue) => {
      const path = issue.path.join('.');
      return path ? `${path}: ${issue.message}` : issue.message;
    })
    .join('; ');
  throw new HttpError(422, detail);
}
