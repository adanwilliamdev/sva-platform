import { Router } from 'express';
import { z } from 'zod';
import type { Db } from '../db.js';
import { nowIso } from '../db.js';
import { currentUser, requireAuth, requireRole } from '../middleware/auth.js';
import { calculateCompatibility } from '../services/aiMatcher.js';
import { notifyApplicationStatusChange, notifyNewApplication } from '../services/notifications.js';
import { badRequest, forbidden, notFound, parse } from '../utils/errors.js';
import { intParam, isUniqueViolation } from '../utils/http.js';
import { serializeApplication } from '../utils/serializers.js';

const applySchema = z.object({
  job_id: z.number().int().positive(),
  resume_id: z.number().int().positive(),
});

const statusQuery = z.object({ status: z.enum(['pending', 'reviewed', 'accepted', 'rejected']) });

export function applicationsRouter(db: Db): Router {
  const router = Router();
  const auth = requireAuth(db);

  router.post('/', auth, requireRole('candidate', 'Only candidates can apply'), async (req, res) => {
    const user = currentUser(req);
    const data = parse(applySchema, req.body);

    const existing = await db
      .selectFrom('applications')
      .select('id')
      .where('job_id', '=', data.job_id)
      .where('candidate_id', '=', user.id)
      .executeTakeFirst();
    if (existing) throw badRequest('Already applied');

    // O currículo precisa ser do próprio candidato (evita usar o currículo de outra pessoa).
    const resume = await db
      .selectFrom('resumes')
      .selectAll()
      .where('id', '=', data.resume_id)
      .where('user_id', '=', user.id)
      .executeTakeFirst();
    const job = await db.selectFrom('jobs').selectAll().where('id', '=', data.job_id).executeTakeFirst();
    if (!resume || !job) throw notFound('Resume or Job not found');
    if (job.is_active !== 1) throw badRequest('Job is not accepting applications');

    const [score] = calculateCompatibility(
      { skills: resume.skills, experience: resume.experience, education: resume.education, raw_text: resume.raw_text },
      { title: job.title, description: job.description, skills_required: job.skills_required, requirements: job.requirements },
    );

    let application;
    try {
      application = await db
        .insertInto('applications')
        .values({
          job_id: data.job_id,
          resume_id: data.resume_id,
          candidate_id: user.id,
          compatibility_score: score,
          status: 'pending',
          applied_at: nowIso(),
        })
        .returningAll()
        .executeTakeFirstOrThrow();
    } catch (err) {
      if (isUniqueViolation(err)) throw badRequest('Already applied');
      throw err;
    }

    const recruiter = await db.selectFrom('users').select('email').where('id', '=', job.recruiter_id).executeTakeFirst();
    if (recruiter) void notifyNewApplication(recruiter.email, user.full_name, job.title, score);

    res.json(serializeApplication(application));
  });

  // Candidaturas do candidato logado, já com os dados da vaga (evita N+1 no frontend)
  router.get('/my', auth, async (req, res) => {
    const rows = await db
      .selectFrom('applications')
      .innerJoin('jobs', 'jobs.id', 'applications.job_id')
      .selectAll('applications')
      .select(['jobs.title as job_title', 'jobs.company as job_company', 'jobs.location as job_location'])
      .where('applications.candidate_id', '=', currentUser(req).id)
      .orderBy('applications.id')
      .execute();

    res.json(
      rows.map(({ job_title, job_company, job_location, ...application }) => ({
        ...serializeApplication(application),
        job_title,
        job_company,
        job_location,
      })),
    );
  });

  router.get('/job/:jobId', auth, async (req, res) => {
    const jobId = intParam(req.params.jobId, 'job_id');
    const job = await db.selectFrom('jobs').selectAll().where('id', '=', jobId).executeTakeFirst();
    if (!job) throw notFound('Job not found');
    if (job.recruiter_id !== currentUser(req).id) throw forbidden('Not authorized to view these applications');

    const rows = await db
      .selectFrom('applications')
      .leftJoin('users', 'users.id', 'applications.candidate_id')
      .selectAll('applications')
      .select('users.full_name as candidate_name')
      .where('applications.job_id', '=', jobId)
      .orderBy('applications.id')
      .execute();

    res.json(
      rows.map(({ candidate_name, ...application }) => ({
        ...serializeApplication(application),
        candidate_name: candidate_name ?? `Candidato #${application.candidate_id}`,
      })),
    );
  });

  router.put('/:id/status', auth, async (req, res) => {
    const applicationId = intParam(req.params.id, 'application_id');
    const { status } = parse(statusQuery, req.query);

    const application = await db.selectFrom('applications').selectAll().where('id', '=', applicationId).executeTakeFirst();
    if (!application) throw notFound('Application not found');

    const job = await db.selectFrom('jobs').selectAll().where('id', '=', application.job_id).executeTakeFirstOrThrow();
    if (job.recruiter_id !== currentUser(req).id) throw forbidden();

    await db.updateTable('applications').set({ status }).where('id', '=', applicationId).execute();

    const candidate = await db.selectFrom('users').select('email').where('id', '=', application.candidate_id).executeTakeFirst();
    if (candidate) void notifyApplicationStatusChange(candidate.email, job.title, status);

    res.json({ message: `Application status updated to ${status}` });
  });

  return router;
}

