import type { RequestHandler } from 'express';
import { rateLimit } from 'express-rate-limit';
import { parseRate } from '../config.js';

/** Limitador em memória (suficiente para um único processo), no formato "5/minute". */
export function createRateLimiter(spec: string): RequestHandler {
  const { limit, windowMs } = parseRate(spec);
  return rateLimit({
    windowMs,
    limit,
    standardHeaders: 'draft-7',
    legacyHeaders: false,
    handler: (_req, res) => {
      res.status(429).json({ detail: `Rate limit exceeded: ${spec.replace('/', ' per 1 ')}` });
    },
  });
}
