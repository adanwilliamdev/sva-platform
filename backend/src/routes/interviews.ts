import { Router } from 'express';
import type { Selectable } from 'kysely';
import { z } from 'zod';
import type { Db, InterviewsTable } from '../db.js';
import { nowIso } from '../db.js';
import { currentUser, requireAuth, requireRole } from '../middleware/auth.js';
import { notifyInterviewScheduled } from '../services/notifications.js';
import { forbidden, notFound, parse } from '../utils/errors.js';
import { intParam } from '../utils/http.js';
import { iso } from '../utils/serializers.js';

const dateSchema = z
  .string()
  .refine((v) => !Number.isNaN(new Date(v).getTime()), 'data/hora inválida')
  .transform((v) => new Date(v));

const createSchema = z.object({
  application_id: z.number().int().positive(),
  scheduled_at: dateSchema,
  location: z.string().nullish(),
  notes: z.string().nullish(),
});

const updateSchema = z.object({
  scheduled_at: dateSchema.optional(),
  location: z.string().nullable().optional(),
  notes: z.string().nullable().optional(),
  status: z.enum(['scheduled', 'completed', 'cancelled']).optional(),
});

export function interviewsRouter(db: Db): Router {
  const router = Router();
  const auth = requireAuth(db);

  async function toResponse(interview: Selectable<InterviewsTable>) {
    const job = await db.selectFrom('jobs').select('title').where('id', '=', interview.job_id).executeTakeFirst();
    const candidate = await db.selectFrom('users').select('full_name').where('id', '=', interview.candidate_id).executeTakeFirst();
    return {
      id: interview.id,
      application_id: interview.application_id,
      job_id: interview.job_id,
      candidate_id: interview.candidate_id,
      recruiter_id: interview.recruiter_id,
      scheduled_at: iso(interview.scheduled_at),
      location: interview.location,
      notes: interview.notes,
      status: interview.status,
      created_at: iso(interview.created_at),
      job_title: job?.title ?? null,
      candidate_name: candidate?.full_name ?? null,
    };
  }

  router.post('/', auth, requireRole('recruiter', 'Only recruiters can schedule interviews'), async (req, res) => {
    const user = currentUser(req);
    const data = parse(createSchema, req.body);

    const application = await db.selectFrom('applications').selectAll().where('id', '=', data.application_id).executeTakeFirst();
    if (!application) throw notFound('Application not found');

    const job = await db.selectFrom('jobs').selectAll().where('id', '=', application.job_id).executeTakeFirst();
    if (!job || job.recruiter_id !== user.id) throw forbidden('Not authorized for this application');

    const interview = await db
      .insertInto('interviews')
      .values({
        application_id: application.id,
        job_id: job.id,
        candidate_id: application.candidate_id,
        recruiter_id: user.id,
        scheduled_at: data.scheduled_at.toISOString(),
        location: data.location ?? null,
        notes: data.notes ?? null,
        status: 'scheduled',
        created_at: nowIso(),
      })
      .returningAll()
      .executeTakeFirstOrThrow();

    const candidate = await db.selectFrom('users').select('email').where('id', '=', application.candidate_id).executeTakeFirst();
    if (candidate) void notifyInterviewScheduled(candidate.email, job.title, data.scheduled_at, data.location);

    res.json(await toResponse(interview));
  });

  // Entrevistas do usuário logado (como candidato ou como recrutador)
  router.get('/my', auth, async (req, res) => {
    const user = currentUser(req);
    const column = user.user_type === 'recruiter' ? 'recruiter_id' : 'candidate_id';
    const interviews = await db.selectFrom('interviews').selectAll().where(column, '=', user.id).orderBy('id').execute();
    res.json(await Promise.all(interviews.map(toResponse)));
  });

  router.put('/:id', auth, async (req, res) => {
    const user = currentUser(req);
    const interviewId = intParam(req.params.id, 'interview_id');
    const body = parse(updateSchema, req.body ?? {});

    const interview = await db.selectFrom('interviews').selectAll().where('id', '=', interviewId).executeTakeFirst();
    if (!interview) throw notFound('Interview not found');
    if (interview.recruiter_id !== user.id) throw forbidden();

    // Só atualiza os campos enviados (equivale ao exclude_unset do pydantic)
    const changes: Partial<Pick<InterviewsTable, 'location' | 'notes' | 'status'>> & { scheduled_at?: string } = {};
    if (body.scheduled_at !== undefined) changes.scheduled_at = body.scheduled_at.toISOString();
    if (body.location !== undefined) changes.location = body.location;
    if (body.notes !== undefined) changes.notes = body.notes;
    if (body.status !== undefined) changes.status = body.status;

    const updated =
      Object.keys(changes).length > 0
        ? await db.updateTable('interviews').set(changes).where('id', '=', interviewId).returningAll().executeTakeFirstOrThrow()
        : interview;

    res.json(await toResponse(updated));
  });

  router.delete('/:id', auth, async (req, res) => {
    const user = currentUser(req);
    const interviewId = intParam(req.params.id, 'interview_id');

    const interview = await db.selectFrom('interviews').selectAll().where('id', '=', interviewId).executeTakeFirst();
    if (!interview) throw notFound('Interview not found');
    if (interview.recruiter_id !== user.id) throw forbidden();

    await db.updateTable('interviews').set({ status: 'cancelled' }).where('id', '=', interviewId).execute();
    res.json({ message: 'Interview cancelled' });
  });

  return router;
}
