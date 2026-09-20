import { readFileSync } from 'node:fs';
import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { apply, bearer, createJob, createResume, makeApp, registerAndLogin } from './helpers.js';

const fixture = (name: string) => readFileSync(new URL(`./fixtures/${name}`, import.meta.url));

describe('currículos', () => {
  it('sem arquivo: raw_text vem das skills', async () => {
    const { app } = await makeApp();
    const cand = await registerAndLogin(app, 'c1', 'candidate');
    const res = await request(app).post('/resumes/').set(bearer(cand)).field('title', 'CV').field('skills', '["Python","Django"]');
    expect(res.status).toBe(200);
    expect(res.body.raw_text).toBe('Python Django');
  });

  it('upload de PDF extrai o texto', async () => {
    const { app } = await makeApp();
    const cand = await registerAndLogin(app, 'c2', 'candidate');
    const res = await request(app).post('/resumes/').set(bearer(cand)).field('title', 'CV PDF').attach('file', fixture('curriculo.pdf'), 'curriculo.pdf');
    expect(res.status).toBe(200);
    expect(res.body.raw_text).toContain('Django');
    expect(res.body.file_name).toBe('curriculo.pdf');
  });

  it('upload de DOCX extrai o texto', async () => {
    const { app } = await makeApp();
    const cand = await registerAndLogin(app, 'c3', 'candidate');
    const res = await request(app).post('/resumes/').set(bearer(cand)).field('title', 'CV DOCX').attach('file', fixture('curriculo.docx'), 'curriculo.docx');
    expect(res.status).toBe(200);
    expect(res.body.raw_text).toContain('Spark');
  });

  it('rejeita extensão inválida, arquivo vazio e arquivo grande', async () => {
    const { app } = await makeApp();
    const cand = await registerAndLogin(app, 'c4', 'candidate');
    const post = () => request(app).post('/resumes/').set(bearer(cand)).field('title', 'CV');

    expect((await post().attach('file', Buffer.from('x'), 'virus.exe')).status).toBe(400);
    expect((await post().attach('file', Buffer.alloc(0), 'vazio.pdf')).status).toBe(400);
    const big = await post().attach('file', Buffer.alloc(6 * 1024 * 1024, 1), 'grande.pdf');
    expect(big.status).toBe(400);
    expect(big.body.detail).toMatch(/muito grande/);
  });

  it('recrutador não pode criar currículo', async () => {
    const { app } = await makeApp();
    const rec = await registerAndLogin(app, 'r1', 'recruiter');
    expect((await request(app).post('/resumes/').set(bearer(rec)).field('title', 'CV')).status).toBe(403);
  });

  it('controle de acesso na leitura por id', async () => {
    const { app } = await makeApp();
    const rec = await registerAndLogin(app, 'r2', 'recruiter');
    const outsider = await registerAndLogin(app, 'r3', 'recruiter');
    const cand = await registerAndLogin(app, 'c5', 'candidate');
    const stranger = await registerAndLogin(app, 'c6', 'candidate');
    const job = await createJob(app, rec);
    const resume = await createResume(app, cand);

    const get = (t: string) => request(app).get(`/resumes/${resume.id}`).set(bearer(t));
    expect((await get(cand)).status).toBe(200);
    expect((await get(stranger)).status).toBe(403);
    expect((await get(rec)).status).toBe(403); // ainda não se candidatou a uma vaga dele
    await apply(app, cand, job.id, resume.id);
    expect((await get(rec)).status).toBe(200);
    expect((await get(outsider)).status).toBe(403);
  });

  it('exclui currículo, exceto se estiver em candidatura', async () => {
    const { app } = await makeApp();
    const rec = await registerAndLogin(app, 'r4', 'recruiter');
    const cand = await registerAndLogin(app, 'c7', 'candidate');
    const job = await createJob(app, rec);
    const used = await createResume(app, cand);
    const free = await createResume(app, cand);
    await apply(app, cand, job.id, used.id);

    expect((await request(app).delete(`/resumes/${used.id}`).set(bearer(cand))).status).toBe(409);
    expect((await request(app).delete(`/resumes/${free.id}`).set(bearer(cand))).status).toBe(200);
    expect((await request(app).get('/resumes/').set(bearer(cand))).body).toHaveLength(1);
  });
});
