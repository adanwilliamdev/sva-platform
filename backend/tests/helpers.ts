import type { Express } from 'express';
import { sql } from 'kysely';
import request from 'supertest';
import { createApp } from '../src/app.js';
import { createDb, migrate, type DbHandle } from '../src/db.js';

/**
 * Por padrão os testes usam SQLite em memória. Com TEST_DATABASE_URL apontando para um
 * PostgreSQL descartável, rodam contra ele (use `--no-file-parallelism`): o schema é recriado a cada teste.
 */
export async function makeApp(): Promise<{ app: Express; handle: DbHandle }> {
  const url = process.env.TEST_DATABASE_URL;
  const handle = url ? createDb({ databaseUrl: url }) : createDb({ sqlitePath: ':memory:' });
  if (url) {
    await sql`drop schema public cascade`.execute(handle.db);
    await sql`create schema public`.execute(handle.db);
  }
  await migrate(handle);
  return { app: createApp(handle), handle };
}

export const bearer = (token: string) => ({ Authorization: `Bearer ${token}` });

export async function registerAndLogin(app: Express, username: string, userType: 'candidate' | 'recruiter'): Promise<string> {
  await request(app).post('/auth/register').send({
    email: `${username}@teste.com`,
    username,
    password: 'senha123',
    full_name: username,
    user_type: userType,
  });
  const res = await request(app).post('/auth/login').send({ username, password: 'senha123' });
  if (res.status !== 200) throw new Error(`login falhou: ${res.text}`);
  return res.body.access_token as string;
}

export async function createJob(app: Express, token: string, overrides: Record<string, unknown> = {}) {
  const res = await request(app)
    .post('/jobs/')
    .set(bearer(token))
    .send({
      title: 'Desenvolvedor Python',
      company: 'TechCorp',
      description: 'Vaga para desenvolvedor Python pleno',
      requirements: '3 anos de experiencia',
      skills_required: JSON.stringify(['Python', 'Django', 'SQL']),
      location: 'Remoto',
      salary_range: 'R$ 8.000',
      ...overrides,
    });
  if (res.status !== 200) throw new Error(res.text);
  return res.body as { id: number };
}

export async function createResume(app: Express, token: string, skills: string[] = ['Python']) {
  const res = await request(app)
    .post('/resumes/')
    .set(bearer(token))
    .field('title', 'CV')
    .field('skills', JSON.stringify(skills));
  if (res.status !== 200) throw new Error(res.text);
  return res.body as { id: number };
}

export async function apply(app: Express, token: string, jobId: number, resumeId: number) {
  return request(app).post('/applications/').set(bearer(token)).send({ job_id: jobId, resume_id: resumeId });
}
