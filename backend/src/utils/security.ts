import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import { config } from '../config.js';

// bcryptjs gera/valida hashes "$2a$/$2b$" - compatíveis com os gerados pelo passlib (Python),
// então senhas de uma base antiga continuam válidas.
export const hashPassword = (plain: string): Promise<string> => bcrypt.hash(plain, config.bcryptRounds);

export const verifyPassword = (plain: string, hashed: string): Promise<boolean> => bcrypt.compare(plain, hashed);

export function createAccessToken(username: string, expiresInMinutes = config.accessTokenExpireMinutes): string {
  return jwt.sign({ sub: username }, config.secretKey, {
    algorithm: config.algorithm,
    expiresIn: expiresInMinutes * 60,
  });
}

/** Retorna o `sub` (username) do token, ou null se o token for inválido/expirado. */
export function decodeToken(token: string): string | null {
  try {
    const payload = jwt.verify(token, config.secretKey, { algorithms: [config.algorithm] });
    if (typeof payload === 'object' && typeof payload.sub === 'string') return payload.sub;
    return null;
  } catch {
    return null;
  }
}
