import { Router } from 'express';
import multer from 'multer';
import { z } from 'zod';
import { config } from '../config.js';
import type { Db } from '../db.js';
import { nowIso } from '../db.js';
import { currentUser, requireAuth } from '../middleware/auth.js';
import { createRateLimiter } from '../middleware/rateLimit.js';
import { badRequest, parse, unauthorized } from '../utils/errors.js';
import { isUniqueViolation } from '../utils/http.js';
import { createAccessToken, hashPassword, verifyPassword } from '../utils/security.js';
import { serializeUser } from '../utils/serializers.js';

const registerSchema = z.object({
  email: z.email(),
  username: z.string().trim().min(1).max(64),
  full_name: z.string().trim().min(1).max(200),
  // bcrypt só considera os primeiros 72 bytes da senha
  password: z
    .string()
    .min(6, 'a senha deve ter pelo menos 6 caracteres')
    .refine((p) => Buffer.byteLength(p) <= 72, 'a senha deve ter no máximo 72 bytes'),
  user_type: z.enum(['candidate', 'recruiter']),
});

const loginSchema = z.object({ username: z.string().min(1), password: z.string().min(1) });

export function authRouter(db: Db): Router {
  const router = Router();
  const auth = requireAuth(db);
  const loginLimiter = createRateLimiter(config.rateLimitLogin);
  // O login aceita JSON, x-www-form-urlencoded e multipart (formato OAuth2 da API original).
  const formParser = multer().none();

  router.post('/register', async (req, res) => {
    const data = parse(registerSchema, req.body);

    const existing = await db
      .selectFrom('users')
      .select('id')
      .where((eb) => eb.or([eb('email', '=', data.email), eb('username', '=', data.username)]))
      .executeTakeFirst();
    if (existing) throw badRequest('Email or username already registered');

    try {
      const user = await db
        .insertInto('users')
        .values({
          email: data.email,
          username: data.username,
          full_name: data.full_name,
          user_type: data.user_type,
          hashed_password: await hashPassword(data.password),
          is_active: 1,
          created_at: nowIso(),
        })
        .returningAll()
        .executeTakeFirstOrThrow();
      res.json(serializeUser(user));
    } catch (err) {
      if (isUniqueViolation(err)) throw badRequest('Email or username already registered');
      throw err;
    }
  });

  router.post('/login', loginLimiter, formParser, async (req, res) => {
    const { username, password } = parse(loginSchema, req.body);

    const user = await db.selectFrom('users').selectAll().where('username', '=', username).executeTakeFirst();
    if (!user || !(await verifyPassword(password, user.hashed_password))) {
      throw unauthorized('Incorrect username or password');
    }

    res.json({ access_token: createAccessToken(user.username), token_type: 'bearer' });
  });

  router.get('/me', auth, (req, res) => {
    res.json(serializeUser(currentUser(req)));
  });

  return router;
}
