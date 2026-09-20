import cors from 'cors';
import express, { type Express } from 'express';
import helmet from 'helmet';
import { config } from './config.js';
import type { DbHandle } from './db.js';
import { errorHandler, notFoundHandler } from './middleware/error.js';
import { createRateLimiter } from './middleware/rateLimit.js';
import { analyticsRouter } from './routes/analytics.js';
import { applicationsRouter } from './routes/applications.js';
import { authRouter } from './routes/auth.js';
import { chatRouter } from './routes/chat.js';
import { interviewsRouter } from './routes/interviews.js';
import { jobsRouter } from './routes/jobs.js';
import { resumesRouter } from './routes/resumes.js';

/** Monta a aplicação Express. Separada do `listen` para poder ser testada com supertest. */
export function createApp({ db }: DbHandle): Express {
  const app = express();

  app.set('trust proxy', config.trustProxy);
  app.disable('x-powered-by');

  app.use(helmet({ crossOriginResourcePolicy: { policy: 'cross-origin' } }));
  app.use(cors({ origin: config.allowedOrigins, credentials: true }));
  app.use(createRateLimiter(config.rateLimitDefault));
  app.use(express.json());
  app.use(express.urlencoded({ extended: false }));

  app.get('/', (_req, res) => {
    res.json({ message: 'Welcome to SVA - Sua Vaga Aqui API' });
  });
  app.get('/health', (_req, res) => {
    res.json({ status: 'healthy' });
  });

  app.use('/auth', authRouter(db));
  app.use('/resumes', resumesRouter(db));
  app.use('/jobs', jobsRouter(db));
  app.use('/applications', applicationsRouter(db));
  app.use('/chat', chatRouter(db));
  app.use('/interviews', interviewsRouter(db));
  app.use('/analytics', analyticsRouter(db));

  app.use(notFoundHandler);
  app.use(errorHandler);
  return app;
}
