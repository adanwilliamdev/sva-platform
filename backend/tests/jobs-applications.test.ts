import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { apply, bearer, createJob, createResume, makeApp, registerAndLogin } from './helpers.js';

describe('vagas', () => {
  it('só recrutador cria vaga', async () => {
    const { app } = await makeApp();
    const token = await registerAndLogin(app, 'cand1', 'candidate');
    const res = await request(app).post('/jobs/').set(bearer(token)).send({ title: 'X', company: 'Y', description: 'Z' });
    expect(res.status).toBe(403);
  });

  it('recrutador cria e lista (endpoint público)', async () => {
    const { app } = await makeApp();
    const token = await registerAndLogin(app, 'rec1', 'recruiter');
    const job = await createJob(app, token);
    const res = await request(app).get('/jobs/');
    expect(res.status).toBe(200);
    expect(res.body.some((j: { id: number }) => j.id === job.id)).toBe(true);
  });

  it('encerrar vaga a tira da listagem ativa; só o dono pode', async () => {
    const { app } = await makeApp();
    const owner = await registerAndLogin(app, 'own', 'recruiter');
    const other = await registerAndLogin(app, 'oth', 'recruiter');
    const job = await createJob(app, owner);

    expect((await request(app).put(`/jobs/${job.id}?is_active=0`).set(bearer(other))).status).toBe(403);
    const closed = await request(app).put(`/jobs/${job.id}?is_active=0`).set(bearer(owner));
    expect(closed.body.message).toBe('Vaga encerrada com sucesso');
    expect((await request(app).get('/jobs/')).body).toHaveLength(0);
    expect((await request(app).get('/jobs/?active_only=false')).body).toHaveLength(1);
    expect((await request(app).get('/jobs/recruiter').set(bearer(owner))).body).toHaveLength(1);
  });

  it('id inválido retorna 422 e inexistente 404', async () => {
    const { app } = await makeApp();
    const token = await registerAndLogin(app, 'r', 'recruiter');
    expect((await request(app).get('/jobs/abc').set(bearer(token))).status).toBe(422);
    expect((await request(app).get('/jobs/999').set(bearer(token))).status).toBe(404);
  });
});

describe('candidaturas', () => {
  it('candidato aplica e o score é calculado', async () => {
    const { app } = await makeApp();
    const rec = await registerAndLogin(app, 'rec2', 'recruiter');
    const cand = await registerAndLogin(app, 'cand2', 'candidate');
    const job = await createJob(app, rec);
    const resume = await createResume(app, cand, ['Python', 'Django', 'SQL']);

    const res = await apply(app, cand, job.id, resume.id);
    expect(res.status).toBe(200);
    expect(res.body.compatibility_score).toBeGreaterThan(0);
    expect(res.body.status).toBe('pending');
  });

  it('não permite candidatura duplicada', async () => {
    const { app } = await makeApp();
    const rec = await registerAndLogin(app, 'rec3', 'recruiter');
    const cand = await registerAndLogin(app, 'cand3', 'candidate');
    const job = await createJob(app, rec);
    const resume = await createResume(app, cand);
    await apply(app, cand, job.id, resume.id);
    expect((await apply(app, cand, job.id, resume.id)).status).toBe(400);
  });

  it('recrutador não pode aplicar; não se usa currículo de outro; vaga fechada recusa', async () => {
    const { app } = await makeApp();
    const rec = await registerAndLogin(app, 'rec4', 'recruiter');
    const a = await registerAndLogin(app, 'candA', 'candidate');
    const b = await registerAndLogin(app, 'candB', 'candidate');
    const job = await createJob(app, rec);
    const resumeA = await createResume(app, a);
    const resumeB = await createResume(app, b);

    expect((await apply(app, rec, job.id, resumeA.id)).status).toBe(403);
    expect((await apply(app, b, job.id, resumeA.id)).status).toBe(404); // currículo de outra pessoa
    await request(app).put(`/jobs/${job.id}?is_active=0`).set(bearer(rec));
    expect((await apply(app, b, job.id, resumeB.id)).status).toBe(400);
  });

  it('recrutador vê candidaturas só da própria vaga; candidato vê as suas com dados da vaga', async () => {
    const { app } = await makeApp();
    const recA = await registerAndLogin(app, 'recA', 'recruiter');
    const recB = await registerAndLogin(app, 'recB', 'recruiter');
    const cand = await registerAndLogin(app, 'candX', 'candidate');
    const job = await createJob(app, recA, { title: 'Vaga A' });
    const resume = await createResume(app, cand);
    await apply(app, cand, job.id, resume.id);

    expect((await request(app).get(`/applications/job/${job.id}`).set(bearer(recB))).status).toBe(403);
    const ok = await request(app).get(`/applications/job/${job.id}`).set(bearer(recA));
    expect(ok.body).toHaveLength(1);
    expect(ok.body[0].candidate_name).toBe('candX');

    const mine = await request(app).get('/applications/my').set(bearer(cand));
    expect(mine.body[0].job_title).toBe('Vaga A');
  });

  it('atualiza status (valida valor) e só o dono da vaga', async () => {
    const { app } = await makeApp();
    const rec = await registerAndLogin(app, 'rec5', 'recruiter');
    const other = await registerAndLogin(app, 'rec6', 'recruiter');
    const cand = await registerAndLogin(app, 'cand5', 'candidate');
    const job = await createJob(app, rec);
    const resume = await createResume(app, cand);
    const application = (await apply(app, cand, job.id, resume.id)).body;

    expect((await request(app).put(`/applications/${application.id}/status?status=accepted`).set(bearer(other))).status).toBe(403);
    expect((await request(app).put(`/applications/${application.id}/status?status=foo`).set(bearer(rec))).status).toBe(422);
    const ok = await request(app).put(`/applications/${application.id}/status?status=accepted`).set(bearer(rec));
    expect(ok.body.message).toBe('Application status updated to accepted');
  });
});

describe('analytics', () => {
  it('consolida métricas do recrutador', async () => {
    const { app } = await makeApp();
    const rec = await registerAndLogin(app, 'recAn', 'recruiter');
    const cand = await registerAndLogin(app, 'candAn', 'candidate');
    const job = await createJob(app, rec);
    const resume = await createResume(app, cand, ['Python', 'Django', 'SQL']);
    const application = (await apply(app, cand, job.id, resume.id)).body;
    await request(app).put(`/applications/${application.id}/status?status=accepted`).set(bearer(rec));

    const res = await request(app).get('/analytics/recruiter').set(bearer(rec));
    expect(res.status).toBe(200);
    expect(res.body.total_jobs).toBe(1);
    expect(res.body.total_applications).toBe(1);
    expect(res.body.approval_rate).toBe(100);
    expect(res.body.avg_compatibility_score).toBeGreaterThan(0);
    expect(res.body.applications_trend_7d).toHaveLength(7);
    expect(res.body.applications_trend_7d.at(-1).count).toBe(1);
    expect(res.body.top_candidates[0].candidate_name).toBe('candAn');
  });

  it('candidato não acessa analytics', async () => {
    const { app } = await makeApp();
    const token = await registerAndLogin(app, 'candNo', 'candidate');
    expect((await request(app).get('/analytics/recruiter').set(bearer(token))).status).toBe(403);
  });
});
