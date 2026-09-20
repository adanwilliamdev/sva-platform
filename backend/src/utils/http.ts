import { z } from 'zod';
import { HttpError } from './errors.js';

const idSchema = z.coerce.number().int().positive();

/** Lê um parâmetro de rota numérico (ex.: /jobs/:id); 422 se não for um inteiro positivo. */
export function intParam(value: unknown, name = 'id'): number {
  const result = idSchema.safeParse(value);
  if (!result.success) throw new HttpError(422, `${name}: deve ser um inteiro positivo`);
  return result.data;
}

/** Detecta violação de UNIQUE em SQLite (better-sqlite3) e PostgreSQL. */
export function isUniqueViolation(err: unknown): boolean {
  const e = err as { code?: string } | null;
  return e?.code === 'SQLITE_CONSTRAINT_UNIQUE' || e?.code === 'SQLITE_CONSTRAINT_PRIMARYKEY' || e?.code === '23505';
}
