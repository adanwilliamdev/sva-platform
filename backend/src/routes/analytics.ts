import { Router } from 'express';
import type { Db } from '../db.js';
import { currentUser, requireAuth, requireRole } from '../middleware/auth.js';
import { iso, round2 } from '../utils/serializers.js';

const DAY_MS = 86_400_000;

/** Dashboard consolidado do recrutador em uma única chamada (evita N+1 no frontend). */
export function analyticsRouter(db: Db): Router {
  const router = Router();
  const auth = requireAuth(db);

  router.get('/recruiter', auth, requireRole('recruiter', 'Only recruiters can access analytics'), async (req, res) => {
    const user = currentUser(req);

    const jobs = await db.selectFrom('jobs').selectAll().where('recruiter_id', '=', user.id).orderBy('id').execute();
    const jobIds = jobs.map((j) => j.id);

    const applications = jobIds.length
      ? await db.selectFrom('applications').selectAll().where('job_id', 'in', jobIds).orderBy('id').execute()
      : [];

    const statusCounts: Record<string, number> = {};
    for (const a of applications) statusCounts[a.status] = (statusCounts[a.status] ?? 0) + 1;

    const scores = applications.map((a) => a.compatibility_score).filter((s): s is number => s !== null);
    const avgScore = scores.length ? round2(scores.reduce((s, x) => s + x, 0) / scores.length) : 0;

    const accepted = statusCounts.accepted ?? 0;
    const approvalRate = applications.length ? round2((accepted / applications.length) * 100) : 0;

    // Tendência dos últimos 7 dias (datas em UTC)
    const today = new Date();
    const trend = [];
    for (let i = 6; i >= 0; i--) {
      const day = new Date(today.getTime() - i * DAY_MS).toISOString().slice(0, 10);
      const count = applications.filter((a) => iso(a.applied_at).slice(0, 10) === day).length;
      trend.push({ date: day, count });
    }

    // Ranking das vagas com mais candidaturas
    const appsByJob = new Map<number, typeof applications>();
    for (const a of applications) appsByJob.set(a.job_id, [...(appsByJob.get(a.job_id) ?? []), a]);

    const jobsSummary = jobs
      .map((job) => {
        const apps = appsByJob.get(job.id) ?? [];
        return {
          job_id: job.id,
          title: job.title,
          company: job.company,
          is_active: job.is_active,
          applications: apps.length,
          avg_score: apps.length ? round2(apps.reduce((s, a) => s + (a.compatibility_score ?? 0), 0) / apps.length) : 0,
        };
      })
      .sort((a, b) => b.applications - a.applications);

    const candidateIds = [...new Set(applications.map((a) => a.candidate_id))];
    const candidates = candidateIds.length
      ? await db.selectFrom('users').select(['id', 'full_name']).where('id', 'in', candidateIds).execute()
      : [];
    const candidateName = new Map(candidates.map((c) => [c.id, c.full_name]));
    const jobTitle = new Map(jobs.map((j) => [j.id, j.title]));

    const topCandidates = applications
      .map((a) => ({
        application_id: a.id,
        candidate_name: candidateName.get(a.candidate_id) ?? `Candidato #${a.candidate_id}`,
        job_title: jobTitle.get(a.job_id) ?? null,
        job_id: a.job_id,
        status: a.status,
        compatibility_score: a.compatibility_score ?? 0,
      }))
      .sort((a, b) => b.compatibility_score - a.compatibility_score)
      .slice(0, 5);

    res.json({
      total_jobs: jobs.length,
      active_jobs: jobs.filter((j) => j.is_active === 1).length,
      total_applications: applications.length,
      approval_rate: approvalRate,
      avg_compatibility_score: avgScore,
      status_breakdown: {
        pending: statusCounts.pending ?? 0,
        reviewed: statusCounts.reviewed ?? 0,
        accepted: accepted,
        rejected: statusCounts.rejected ?? 0,
      },
      applications_trend_7d: trend,
      top_jobs: jobsSummary.slice(0, 5),
      top_candidates: topCandidates,
      jobs: jobsSummary,
    });
  });

  return router;
}
