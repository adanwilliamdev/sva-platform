import { Router } from 'express';
import { z } from 'zod';
import type { Db } from '../db.js';
import { nowIso } from '../db.js';
import { currentUser, requireAuth, requireRole } from '../middleware/auth.js';
import { forbidden, notFound, parse } from '../utils/errors.js';
import { intParam } from '../utils/http.js';
import { serializeJob } from '../utils/serializers.js';

const optionalText = z.string().nullish();

const jobSchema = z.object({
  title: z.string().trim().min(1),
  company: z.string().trim().min(1),
  description: z.string().trim().min(1),
  requirements: optionalText,
  skills_required: optionalText,
  location: optionalText,
  salary_range: optionalText,
});

const listQuery = z.object({
  skip: z.coerce.number().int().min(0).default(0),
  limit: z.coerce.number().int().min(1).max(500).default(100),
  active_only: z
    .enum(['true', 'false', '1', '0'])
    .default('true')
    .transform((v) => v === 'true' || v === '1'),
});

const statusQuery = z.object({ is_active: z.coerce.number().int().min(0).max(1) });

export function jobsRouter(db: Db): Router {
  const router = Router();
  const auth = requireAuth(db);

  router.post('/', auth, requireRole('recruiter', 'Only recruiters can post jobs'), async (req, res) => {
    const data = parse(jobSchema, req.body);
    const job = await db
      .insertInto('jobs')
      .values({
        title: data.title,
        company: data.company,
        description: data.description,
        requirements: data.requirements ?? null,
        skills_required: data.skills_required ?? null,
        location: data.location ?? null,
        salary_range: data.salary_range ?? null,
        recruiter_id: currentUser(req).id,
        is_active: 1,
        created_at: nowIso(),
      })
      .returningAll()
      .executeTakeFirstOrThrow();
    res.json(serializeJob(job));
  });

  // Listagem pública de vagas
  router.get('/', async (req, res) => {
    const { skip, limit, active_only } = parse(listQuery, req.query);
    let query = db.selectFrom('jobs').selectAll().orderBy('id').limit(limit).offset(skip);
    if (active_only) query = query.where('is_active', '=', 1);
    res.json((await query.execute()).map(serializeJob));
  });

  // Precisa vir antes de "/:id"
  router.get('/recruiter', auth, requireRole('recruiter', 'Only recruiters can access'), async (req, res) => {
    const jobs = await db
      .selectFrom('jobs')
      .selectAll()
      .where('recruiter_id', '=', currentUser(req).id)
      .orderBy('id')
      .execute();
    res.json(jobs.map(serializeJob));
  });

  router.get('/:id', auth, async (req, res) => {
    const job = await db.selectFrom('jobs').selectAll().where('id', '=', intParam(req.params.id, 'job_id')).executeTakeFirst();
    if (!job) throw notFound('Job not found');
    res.json(serializeJob(job));
  });

  // Encerrar (is_active=0) ou reabrir (is_active=1) uma vaga
  router.put('/:id', auth, async (req, res) => {
    const jobId = intParam(req.params.id, 'job_id');
    const { is_active } = parse(statusQuery, req.query);

    const job = await db.selectFrom('jobs').selectAll().where('id', '=', jobId).executeTakeFirst();
    if (!job) throw notFound('Job not found');
    if (job.recruiter_id !== currentUser(req).id) throw forbidden();

    await db.updateTable('jobs').set({ is_active }).where('id', '=', jobId).execute();
    res.json({ message: `Vaga ${is_active === 0 ? 'encerrada' : 'reativada'} com sucesso` });
  });

  return router;
}
