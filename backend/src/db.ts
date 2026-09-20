import { mkdirSync } from 'node:fs';
import { dirname } from 'node:path';
import BetterSqlite3 from 'better-sqlite3';
import { Kysely, PostgresDialect, SqliteDialect, type ColumnType, type Generated } from 'kysely';
import pg from 'pg';
import { config } from './config.js';

/**
 * Colunas de data são gravadas pela aplicação como string ISO-8601 (UTC).
 * No SQLite ficam em TEXT; no PostgreSQL em TIMESTAMPTZ (o driver devolve Date).
 * Na leitura usamos sempre `iso()` (ver serializers.ts) para normalizar.
 */
type Timestamp = ColumnType<string | Date, string, string>;

export type UserType = 'candidate' | 'recruiter';
export type ApplicationStatus = 'pending' | 'reviewed' | 'accepted' | 'rejected';
export type InterviewStatus = 'scheduled' | 'completed' | 'cancelled';

export interface UsersTable {
  id: Generated<number>;
  email: string;
  username: string;
  hashed_password: string;
  full_name: string;
  user_type: UserType;
  is_active: number; // 1 | 0
  created_at: Timestamp;
}

export interface ResumesTable {
  id: Generated<number>;
  user_id: number;
  title: string;
  skills: string | null;
  experience: string | null;
  education: string | null;
  raw_text: string | null;
  file_url: string | null;
  file_name: string | null;
  created_at: Timestamp;
  updated_at: ColumnType<string | Date | null, string | null | undefined, string | null>;
}

export interface JobsTable {
  id: Generated<number>;
  recruiter_id: number;
  title: string;
  company: string;
  description: string;
  requirements: string | null;
  skills_required: string | null;
  location: string | null;
  salary_range: string | null;
  is_active: number; // 1 | 0
  created_at: Timestamp;
}

export interface ApplicationsTable {
  id: Generated<number>;
  job_id: number;
  candidate_id: number;
  resume_id: number;
  status: ApplicationStatus;
  compatibility_score: number | null;
  applied_at: Timestamp;
}

export interface ConversationsTable {
  id: Generated<number>;
  job_id: number;
  candidate_id: number;
  recruiter_id: number;
  created_at: Timestamp;
  updated_at: ColumnType<string | Date | null, string | null | undefined, string | null>;
}

export interface MessagesTable {
  id: Generated<number>;
  conversation_id: number;
  sender_id: number;
  message: string;
  is_read: number; // 1 | 0
  created_at: Timestamp;
}

export interface InterviewsTable {
  id: Generated<number>;
  application_id: number;
  job_id: number;
  candidate_id: number;
  recruiter_id: number;
  scheduled_at: Timestamp;
  location: string | null;
  notes: string | null;
  status: InterviewStatus;
  created_at: Timestamp;
}

export interface Database {
  users: UsersTable;
  resumes: ResumesTable;
  jobs: JobsTable;
  applications: ApplicationsTable;
  conversations: ConversationsTable;
  messages: MessagesTable;
  interviews: InterviewsTable;
}

export type Db = Kysely<Database>;
export type Dialect = 'sqlite' | 'postgres';

export interface DbHandle {
  db: Db;
  dialect: Dialect;
}

/** Cria a conexão: PostgreSQL se DATABASE_URL estiver definida, senão SQLite local. */
export function createDb(options: { databaseUrl?: string; sqlitePath?: string } = {}): DbHandle {
  const databaseUrl = options.databaseUrl ?? config.databaseUrl;

  if (databaseUrl) {
    // Algumas plataformas de deploy geram "postgres://" - normaliza para "postgresql://".
    const connectionString = databaseUrl.replace(/^postgres:\/\//, 'postgresql://');
    const pool = new pg.Pool({ connectionString });
    return { db: new Kysely<Database>({ dialect: new PostgresDialect({ pool }) }), dialect: 'postgres' };
  }

  const path = options.sqlitePath ?? config.sqlitePath;
  if (path !== ':memory:') mkdirSync(dirname(path), { recursive: true });
  const sqlite = new BetterSqlite3(path);
  sqlite.pragma('journal_mode = WAL');
  sqlite.pragma('foreign_keys = ON');
  return { db: new Kysely<Database>({ dialect: new SqliteDialect({ database: sqlite }) }), dialect: 'sqlite' };
}

/** Cria as tabelas se ainda não existirem (equivalente ao Base.metadata.create_all do SQLAlchemy). */
export async function migrate({ db, dialect }: DbHandle): Promise<void> {
  const pgSql = dialect === 'postgres';
  const ts = pgSql ? 'timestamptz' : 'text';

  await db.schema
    .createTable('users')
    .ifNotExists()
    .addColumn('id', pgSql ? 'serial' : 'integer', (c) => (pgSql ? c.primaryKey() : c.primaryKey().autoIncrement()))
    .addColumn('email', 'text', (c) => c.notNull().unique())
    .addColumn('username', 'text', (c) => c.notNull().unique())
    .addColumn('hashed_password', 'text', (c) => c.notNull())
    .addColumn('full_name', 'text', (c) => c.notNull())
    .addColumn('user_type', 'text', (c) => c.notNull())
    .addColumn('is_active', 'integer', (c) => c.notNull().defaultTo(1))
    .addColumn('created_at', ts, (c) => c.notNull())
    .execute();

  await db.schema
    .createTable('jobs')
    .ifNotExists()
    .addColumn('id', pgSql ? 'serial' : 'integer', (c) => (pgSql ? c.primaryKey() : c.primaryKey().autoIncrement()))
    .addColumn('recruiter_id', 'integer', (c) => c.notNull().references('users.id'))
    .addColumn('title', 'text', (c) => c.notNull())
    .addColumn('company', 'text', (c) => c.notNull())
    .addColumn('description', 'text', (c) => c.notNull())
    .addColumn('requirements', 'text')
    .addColumn('skills_required', 'text')
    .addColumn('location', 'text')
    .addColumn('salary_range', 'text')
    .addColumn('is_active', 'integer', (c) => c.notNull().defaultTo(1))
    .addColumn('created_at', ts, (c) => c.notNull())
    .execute();

  await db.schema
    .createTable('resumes')
    .ifNotExists()
    .addColumn('id', pgSql ? 'serial' : 'integer', (c) => (pgSql ? c.primaryKey() : c.primaryKey().autoIncrement()))
    .addColumn('user_id', 'integer', (c) => c.notNull().references('users.id'))
    .addColumn('title', 'text', (c) => c.notNull())
    .addColumn('skills', 'text')
    .addColumn('experience', 'text')
    .addColumn('education', 'text')
    .addColumn('raw_text', 'text')
    .addColumn('file_url', 'text')
    .addColumn('file_name', 'text')
    .addColumn('created_at', ts, (c) => c.notNull())
    .addColumn('updated_at', ts)
    .execute();

  await db.schema
    .createTable('applications')
    .ifNotExists()
    .addColumn('id', pgSql ? 'serial' : 'integer', (c) => (pgSql ? c.primaryKey() : c.primaryKey().autoIncrement()))
    .addColumn('job_id', 'integer', (c) => c.notNull().references('jobs.id'))
    .addColumn('candidate_id', 'integer', (c) => c.notNull().references('users.id'))
    // Sem ON DELETE: apagar um currículo já usado em candidatura é bloqueado (ver DELETE /resumes/:id).
    .addColumn('resume_id', 'integer', (c) => c.notNull().references('resumes.id'))
    .addColumn('status', 'text', (c) => c.notNull().defaultTo('pending'))
    .addColumn('compatibility_score', pgSql ? 'double precision' : 'real')
    .addColumn('applied_at', ts, (c) => c.notNull())
    .execute();

  // Impede candidatura duplicada mesmo em requisições concorrentes.
  await db.schema
    .createIndex('applications_job_candidate_uq')
    .ifNotExists()
    .on('applications')
    .columns(['job_id', 'candidate_id'])
    .unique()
    .execute();

  await db.schema
    .createTable('conversations')
    .ifNotExists()
    .addColumn('id', pgSql ? 'serial' : 'integer', (c) => (pgSql ? c.primaryKey() : c.primaryKey().autoIncrement()))
    .addColumn('job_id', 'integer', (c) => c.notNull().references('jobs.id'))
    .addColumn('candidate_id', 'integer', (c) => c.notNull().references('users.id'))
    .addColumn('recruiter_id', 'integer', (c) => c.notNull().references('users.id'))
    .addColumn('created_at', ts, (c) => c.notNull())
    .addColumn('updated_at', ts)
    .execute();

  await db.schema
    .createTable('messages')
    .ifNotExists()
    .addColumn('id', pgSql ? 'serial' : 'integer', (c) => (pgSql ? c.primaryKey() : c.primaryKey().autoIncrement()))
    .addColumn('conversation_id', 'integer', (c) => c.notNull().references('conversations.id'))
    .addColumn('sender_id', 'integer', (c) => c.notNull().references('users.id'))
    .addColumn('message', 'text', (c) => c.notNull())
    .addColumn('is_read', 'integer', (c) => c.notNull().defaultTo(0))
    .addColumn('created_at', ts, (c) => c.notNull())
    .execute();

  await db.schema
    .createTable('interviews')
    .ifNotExists()
    .addColumn('id', pgSql ? 'serial' : 'integer', (c) => (pgSql ? c.primaryKey() : c.primaryKey().autoIncrement()))
    .addColumn('application_id', 'integer', (c) => c.notNull().references('applications.id'))
    .addColumn('job_id', 'integer', (c) => c.notNull().references('jobs.id'))
    .addColumn('candidate_id', 'integer', (c) => c.notNull().references('users.id'))
    .addColumn('recruiter_id', 'integer', (c) => c.notNull().references('users.id'))
    .addColumn('scheduled_at', ts, (c) => c.notNull())
    .addColumn('location', 'text')
    .addColumn('notes', 'text')
    .addColumn('status', 'text', (c) => c.notNull().defaultTo('scheduled'))
    .addColumn('created_at', ts, (c) => c.notNull())
    .execute();
}

/** Momento atual como ISO-8601 UTC, no formato usado em todas as colunas de data. */
export const nowIso = (): string => new Date().toISOString();
