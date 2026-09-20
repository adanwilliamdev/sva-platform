import type { Selectable } from 'kysely';
import type { ApplicationsTable, JobsTable, MessagesTable, ResumesTable, UsersTable } from '../db.js';

/** Normaliza string/Date (SQLite devolve texto, PostgreSQL devolve Date) para ISO-8601 UTC. */
export function iso(value: string | Date): string;
export function iso(value: string | Date | null | undefined): string | null;
export function iso(value: string | Date | null | undefined): string | null {
  if (value === null || value === undefined) return null;
  return new Date(value).toISOString();
}

export const round2 = (n: number): number => Math.round((n + Number.EPSILON) * 100) / 100;

// Os serializers mantêm o contrato JSON (snake_case) da API original em Python.

export const serializeUser = (u: Selectable<UsersTable>) => ({
  id: u.id,
  email: u.email,
  username: u.username,
  full_name: u.full_name,
  user_type: u.user_type,
  is_active: Boolean(u.is_active),
  created_at: iso(u.created_at),
});

export const serializeJob = (j: Selectable<JobsTable>) => ({
  id: j.id,
  recruiter_id: j.recruiter_id,
  title: j.title,
  company: j.company,
  description: j.description,
  requirements: j.requirements,
  skills_required: j.skills_required,
  location: j.location,
  salary_range: j.salary_range,
  is_active: j.is_active,
  created_at: iso(j.created_at),
});

export const serializeResume = (r: Selectable<ResumesTable>) => ({
  id: r.id,
  user_id: r.user_id,
  title: r.title,
  skills: r.skills,
  experience: r.experience,
  education: r.education,
  raw_text: r.raw_text,
  file_name: r.file_name, // novo: o frontend já esperava este campo
  created_at: iso(r.created_at),
});

export const serializeApplication = (a: Selectable<ApplicationsTable>) => ({
  id: a.id,
  job_id: a.job_id,
  resume_id: a.resume_id,
  candidate_id: a.candidate_id,
  status: a.status,
  compatibility_score: a.compatibility_score,
  applied_at: iso(a.applied_at),
});

export const serializeMessage = (m: Selectable<MessagesTable>) => ({
  id: m.id,
  conversation_id: m.conversation_id,
  sender_id: m.sender_id,
  message: m.message,
  is_read: Boolean(m.is_read),
  created_at: iso(m.created_at),
});
