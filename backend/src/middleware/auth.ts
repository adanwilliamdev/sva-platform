import type { NextFunction, Request, RequestHandler, Response } from 'express';
import type { Selectable } from 'kysely';
import type { Db, UserType, UsersTable } from '../db.js';
import { forbidden, unauthorized } from '../utils/errors.js';
import { decodeToken } from '../utils/security.js';

export type AuthUser = Selectable<UsersTable>;

declare module 'express-serve-static-core' {
  interface Request {
    user?: AuthUser;
  }
}

/** Resolve o usuário a partir do header "Authorization: Bearer <jwt>". */
export async function userFromToken(db: Db, token: string | undefined | null): Promise<AuthUser | null> {
  if (!token) return null;
  const username = decodeToken(token);
  if (!username) return null;
  return (await db.selectFrom('users').selectAll().where('username', '=', username).executeTakeFirst()) ?? null;
}

export function requireAuth(db: Db): RequestHandler {
  return async (req: Request, _res: Response, next: NextFunction) => {
    const header = req.headers.authorization;
    if (!header) throw unauthorized('Not authenticated');

    const [scheme, token] = header.split(' ');
    if (scheme?.toLowerCase() !== 'bearer' || !token) throw unauthorized('Not authenticated');

    const username = decodeToken(token);
    if (!username) throw unauthorized('Invalid authentication credentials');

    const user = await userFromToken(db, token);
    if (!user) throw unauthorized('User not found');

    req.user = user;
    next();
  };
}

/** Exige um tipo de usuário (recruiter/candidate); 403 com a mensagem informada. */
export const requireRole =
  (role: UserType, message: string): RequestHandler =>
  (req, _res, next) => {
    if (req.user?.user_type !== role) throw forbidden(message);
    next();
  };

/** Usuário autenticado da requisição (só use depois de requireAuth). */
export function currentUser(req: Request): AuthUser {
  if (!req.user) throw unauthorized('Not authenticated');
  return req.user;
}
