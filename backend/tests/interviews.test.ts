import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { apply, bearer, createJob, createResume, makeApp, registerAndLogin } from './helpers.js';

async function setup() {
  const { app } = await makeApp();
  const rec = await registerAndLogin(app, 'recInt', 'recruiter');
  const cand = await registerAndLogin(app, 'candInt', 'candidate');
  const job = await createJob(app, rec, { title: 'Vaga Teste' });
  const resume = await createResume(app, cand);
  const application = (await apply(app, cand, job.id, resume.id)).body as { id: number };
  return { app, rec, cand, application };
}

describe('entrevistas', () => {
  it('recrutador agenda entrevista', async () => {
    const { app, rec, application } = await setup();
    const res = await request(app).post('/interviews/').set(bearer(rec)).send({
      application_id: application.id,
      scheduled_at: '2026-09-01T14:00:00',
      location: 'https://meet.example.com/abc',
      notes: 'Entrevista técnica',
    });
    expect(res.status).toBe(200);
    expect(res.body.status).toBe('scheduled');
    expect(res.body.job_title).toBe('Vaga Teste');
  });

  it('candidato não agenda', async () => {
    const { app, cand, application } = await setup();
    const res = await request(app).post('/interviews/').set(bearer(cand)).send({ application_id: application.id, scheduled_at: '2026-09-01T14:00:00' });
    expect(res.status).toBe(403);
  });

  it('data inválida retorna 422', async () => {
    const { app, rec, application } = await setup();
    const res = await request(app).post('/interviews/').set(bearer(rec)).send({ application_id: application.id, scheduled_at: 'amanhã' });
    expect(res.status).toBe(422);
  });

  it('candidato vê a própria entrevista', async () => {
    const { app, rec, cand, application } = await setup();
    await request(app).post('/interviews/').set(bearer(rec)).send({ application_id: application.id, scheduled_at: '2026-09-01T14:00:00' });
    const res = await request(app).get('/interviews/my').set(bearer(cand));
    expect(res.body).toHaveLength(1);
  });

  it('recrutador atualiza parcialmente e cancela', async () => {
    const { app, rec, application } = await setup();
    const created = (await request(app).post('/interviews/').set(bearer(rec)).send({ application_id: application.id, scheduled_at: '2026-09-01T14:00:00', notes: 'n' })).body;

    const updated = await request(app).put(`/interviews/${created.id}`).set(bearer(rec)).send({ location: 'Sala 2' });
    expect(updated.body.location).toBe('Sala 2');
    expect(updated.body.notes).toBe('n'); // não enviado = preservado

    expect((await request(app).delete(`/interviews/${created.id}`).set(bearer(rec))).status).toBe(200);
    const listed = await request(app).get('/interviews/my').set(bearer(rec));
    expect(listed.body[0].status).toBe('cancelled');
  });
});
