import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { bearer, makeApp, registerAndLogin } from './helpers.js';

const payload = { email: 'novo@teste.com', username: 'novo', password: 'senha123', full_name: 'Novo Usuario', user_type: 'candidate' };

describe('auth', () => {
  it('registra novo usuário sem expor a senha', async () => {
    const { app } = await makeApp();
    const res = await request(app).post('/auth/register').send(payload);
    expect(res.status).toBe(200);
    expect(res.body.username).toBe('novo');
    expect(res.body.hashed_password).toBeUndefined();
    expect(res.body.is_active).toBe(true);
  });

  it('rejeita username duplicado', async () => {
    const { app } = await makeApp();
    await request(app).post('/auth/register').send(payload);
    const res = await request(app).post('/auth/register').send({ ...payload, email: 'outro@teste.com' });
    expect(res.status).toBe(400);
    expect(res.body.detail).toBe('Email or username already registered');
  });

  it('valida user_type, e-mail e senha curta (422 com detail em string)', async () => {
    const { app } = await makeApp();
    for (const bad of [{ user_type: 'admin' }, { email: 'x' }, { password: '123' }]) {
      const res = await request(app).post('/auth/register').send({ ...payload, ...bad });
      expect(res.status).toBe(422);
      expect(typeof res.body.detail).toBe('string');
    }
  });

  it('login com credenciais corretas (JSON, form e multipart)', async () => {
    const { app } = await makeApp();
    await request(app).post('/auth/register').send(payload);
    const json = await request(app).post('/auth/login').send({ username: 'novo', password: 'senha123' });
    const form = await request(app).post('/auth/login').type('form').send({ username: 'novo', password: 'senha123' });
    const multi = await request(app).post('/auth/login').field('username', 'novo').field('password', 'senha123');
    for (const res of [json, form, multi]) {
      expect(res.status).toBe(200);
      expect(res.body.token_type).toBe('bearer');
    }
  });

  it('senha errada retorna 401', async () => {
    const { app } = await makeApp();
    await request(app).post('/auth/register').send(payload);
    const res = await request(app).post('/auth/login').send({ username: 'novo', password: 'errada' });
    expect(res.status).toBe(401);
  });

  it('/auth/me exige token', async () => {
    const { app } = await makeApp();
    expect((await request(app).get('/auth/me')).status).toBe(401);
    expect((await request(app).get('/auth/me').set(bearer('lixo'))).status).toBe(401);
  });

  it('/auth/me com token válido', async () => {
    const { app } = await makeApp();
    const token = await registerAndLogin(app, 'meuser', 'recruiter');
    const res = await request(app).get('/auth/me').set(bearer(token));
    expect(res.status).toBe(200);
    expect(res.body.username).toBe('meuser');
  });

  it('limita tentativas de login (5/min)', async () => {
    const { app } = await makeApp();
    let last = 0;
    for (let i = 0; i < 6; i++) {
      last = (await request(app).post('/auth/login').send({ username: 'x', password: 'y' })).status;
    }
    expect(last).toBe(429);
  });

  it('aceita hash bcrypt gerado pelo passlib (base migrada do Python)', async () => {
    const { app, handle } = await makeApp();
    // hash de "123456" gerado com passlib 1.7.4 + bcrypt 4.0.1 (a stack da API antiga)
    const passlibHash = '$2b$12$Tl7biGO1sTOWyN3Jidkq4eREd.7pWO40Q2cFOfPePDMLH7kTH.ER.';
    await handle.db
      .insertInto('users')
      .values({ email: 'a@a.com', username: 'legacy', hashed_password: passlibHash, full_name: 'L', user_type: 'candidate', is_active: 1, created_at: new Date().toISOString() })
      .execute();
    const ok = await request(app).post('/auth/login').send({ username: 'legacy', password: '123456' });
    expect(ok.status).toBe(200);
    const bad = await request(app).post('/auth/login').send({ username: 'legacy', password: 'outra' });
    expect(bad.status).toBe(401);
  });
});
