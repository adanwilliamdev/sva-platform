import { existsSync } from 'node:fs';

// Carrega o .env (se existir) sem depender de biblioteca externa.
// Variáveis já definidas no ambiente têm precedência.
if (existsSync('.env')) {
  try {
    process.loadEnvFile('.env');
  } catch {
    /* .env inválido: segue com o ambiente atual */
  }
}

const env = process.env;

const DEFAULT_SECRET = 'sua-chave-secreta-temporaria-para-desenvolvimento-123456';

function bool(value: string | undefined, fallback: boolean): boolean {
  if (value === undefined || value.trim() === '') return fallback;
  return ['1', 'true', 'yes', 'on'].includes(value.trim().toLowerCase());
}

function int(value: string | undefined, fallback: number): number {
  const n = Number.parseInt(value ?? '', 10);
  return Number.isFinite(n) ? n : fallback;
}

/** Converte "5/minute" em { limit: 5, windowMs: 60000 } (formato herdado do slowapi). */
export function parseRate(spec: string): { limit: number; windowMs: number } {
  const match = /^\s*(\d+)\s*\/\s*(second|minute|hour|day)s?\s*$/i.exec(spec);
  if (!match) throw new Error(`Formato de rate limit inválido: "${spec}" (use ex.: 5/minute)`);
  const units = { second: 1_000, minute: 60_000, hour: 3_600_000, day: 86_400_000 } as const;
  return {
    limit: Number(match[1]),
    windowMs: units[match[2]!.toLowerCase() as keyof typeof units],
  };
}

export const config = {
  nodeEnv: env.NODE_ENV ?? 'development',
  port: int(env.PORT, 8000),
  trustProxy: env.TRUST_PROXY === undefined || env.TRUST_PROXY === ''
    ? false
    : /^\d+$/.test(env.TRUST_PROXY)
      ? Number(env.TRUST_PROXY)
      : bool(env.TRUST_PROXY, false),

  secretKey: env.SECRET_KEY ?? DEFAULT_SECRET,
  algorithm: 'HS256' as const,
  bcryptRounds: int(env.BCRYPT_ROUNDS, 12),
  accessTokenExpireMinutes: int(env.ACCESS_TOKEN_EXPIRE_MINUTES, 30),

  databaseUrl: env.DATABASE_URL?.trim() || undefined,
  sqlitePath: env.SQLITE_PATH?.trim() || './data/sva.db',

  uploadDir: env.UPLOAD_DIR?.trim() || './uploads',
  maxUploadSizeMb: int(env.MAX_UPLOAD_SIZE_MB, 5),
  allowedResumeExtensions: (env.ALLOWED_RESUME_EXTENSIONS ?? '.pdf,.docx,.doc')
    .split(',')
    .map((e) => e.trim().toLowerCase())
    .filter(Boolean),

  rateLimitLogin: env.RATE_LIMIT_LOGIN ?? '5/minute',
  rateLimitDefault: env.RATE_LIMIT_DEFAULT ?? '100/minute',

  notificationsEnabled: bool(env.NOTIFICATIONS_ENABLED, true),
  notificationTimezone: env.NOTIFICATION_TIMEZONE?.trim() || 'America/Sao_Paulo',
  smtp: {
    host: env.SMTP_HOST?.trim() || undefined,
    port: int(env.SMTP_PORT, 587),
    user: env.SMTP_USER?.trim() || undefined,
    password: env.SMTP_PASSWORD || undefined,
    from: env.SMTP_FROM ?? 'no-reply@sva-platform.local',
  },

  allowedOrigins: (env.ALLOWED_ORIGINS ?? 'http://localhost:3000,http://127.0.0.1:3000')
    .split(',')
    .map((o) => o.trim())
    .filter(Boolean),

  runSeed: bool(env.RUN_SEED, false),
};

export type Config = typeof config;

/** Recusa subir em produção com a chave JWT padrão (que é pública no repositório). */
export function assertProductionSafe(cfg: Config = config): void {
  if (cfg.nodeEnv === 'production' && cfg.secretKey === DEFAULT_SECRET) {
    throw new Error('SECRET_KEY padrão detectada em produção. Defina um SECRET_KEY forte e único.');
  }
}
