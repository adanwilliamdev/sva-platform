import { createServer, type Server } from 'node:http';
import type { AddressInfo } from 'node:net';
import { io as connect, type Socket } from 'socket.io-client';
import request from 'supertest';
import { afterEach, describe, expect, it } from 'vitest';
import { createApp } from '../src/app.js';
import { attachSocket } from '../src/socket.js';
import { setIo } from '../src/realtime.js';
import { apply, bearer, createJob, createResume, makeApp, registerAndLogin } from './helpers.js';

async function setup() {
  const ctx = await makeApp();
  const rec = await registerAndLogin(ctx.app, 'recChat', 'recruiter');
  const cand = await registerAndLogin(ctx.app, 'candChat', 'candidate');
  const other = await registerAndLogin(ctx.app, 'candOther', 'candidate');
  const job = await createJob(ctx.app, rec);
  await apply(ctx.app, cand, job.id, (await createResume(ctx.app, cand)).id);
  await apply(ctx.app, other, job.id, (await createResume(ctx.app, other)).id);
  return { ...ctx, rec, cand, other, job };
}

describe('chat REST', () => {
  it('recrutador inicia conversa (com candidate_id opcional) e reaproveita a existente', async () => {
    const { app, rec, cand, job } = await setup();
    const first = await request(app).post(`/chat/conversations/${job.id}/start`).set(bearer(rec)).send({});
    expect(first.body.message).toBe('Conversa iniciada');
    expect((await request(app).post(`/chat/conversations/${job.id}/start`).set(bearer(rec))).body.message).toBe('Conversa já existe');

    const meId = (await request(app).get('/auth/me').set(bearer(cand))).body.id;
    const otherId = meId + 1; // candOther foi registrado depois
    const second = await request(app).post(`/chat/conversations/${job.id}/start`).set(bearer(rec)).send({ candidate_id: otherId });
    expect(second.body.message).toBe('Conversa iniciada');
    expect(second.body.conversation_id).not.toBe(first.body.conversation_id);
  });

  it('candidato não inicia conversa; recrutador de fora também não', async () => {
    const { app, cand, job } = await setup();
    expect((await request(app).post(`/chat/conversations/${job.id}/start`).set(bearer(cand))).status).toBe(403);
    const outsider = await registerAndLogin(app, 'outRec', 'recruiter');
    expect((await request(app).post(`/chat/conversations/${job.id}/start`).set(bearer(outsider))).status).toBe(403);
  });

  it('troca de mensagens, contagem de não lidas e marcação como lida', async () => {
    const { app, rec, cand, other, job } = await setup();
    const { conversation_id: id } = (await request(app).post(`/chat/conversations/${job.id}/start`).set(bearer(rec))).body;

    const sent = await request(app).post(`/chat/conversations/${id}/messages`).set(bearer(rec)).send({ message: 'Olá!' });
    expect(sent.status).toBe(200);
    expect(sent.body.is_read).toBe(false);

    const list = await request(app).get('/chat/conversations').set(bearer(cand));
    expect(list.body[0]).toMatchObject({ last_message: 'Olá!', unread_count: 1, recruiter_name: 'recChat', job_title: 'Desenvolvedor Python' });

    const messages = await request(app).get(`/chat/conversations/${id}/messages`).set(bearer(cand));
    expect(messages.body).toHaveLength(1);
    expect((await request(app).get('/chat/conversations').set(bearer(cand))).body[0].unread_count).toBe(0);

    // terceiros não leem nem escrevem
    expect((await request(app).get(`/chat/conversations/${id}/messages`).set(bearer(other))).status).toBe(403);
    expect((await request(app).post(`/chat/conversations/${id}/messages`).set(bearer(other)).send({ message: 'oi' })).status).toBe(403);
    expect((await request(app).post(`/chat/conversations/${id}/messages`).set(bearer(cand)).send({ message: '  ' })).status).toBe(422);
  });
});

describe('chat em tempo real (Socket.IO)', () => {
  let server: Server | undefined;
  const sockets: Socket[] = [];

  afterEach(async () => {
    sockets.splice(0).forEach((s) => s.close());
    await new Promise((r) => (server ? server.close(() => r(null)) : r(null)));
    setIo(null);
  });

  async function start() {
    const ctx = await setup();
    server = createServer(createApp(ctx.handle));
    attachSocket(server, ctx.handle.db);
    await new Promise<void>((r) => server!.listen(0, r));
    const url = `http://localhost:${(server.address() as AddressInfo).port}`;
    const { conversation_id } = (await request(ctx.app).post(`/chat/conversations/${ctx.job.id}/start`).set(bearer(ctx.rec))).body;
    const client = async (token: string) => {
      const s = connect(url, { auth: { token }, transports: ['websocket'] });
      sockets.push(s);
      await new Promise((res, rej) => { s.on('connect', () => res(null)); s.on('connect_error', rej); });
      return s;
    };
    return { ...ctx, url, conversation_id, client };
  }

  it('rejeita conexão sem token válido', async () => {
    const { url } = await start();
    const s = connect(url, { auth: { token: 'invalido' }, transports: ['websocket'] });
    sockets.push(s);
    const err = await new Promise<Error>((res) => s.on('connect_error', res));
    expect(err.message).toBe('unauthorized');
  });

  it('entrega mensagens em tempo real (socket e REST) só aos participantes', async () => {
    const { rec, cand, other, conversation_id, client, url } = await start();
    const [recSock, candSock, otherSock] = await Promise.all([client(rec), client(cand), client(other)]);

    const join = (s: Socket) => s.emitWithAck('join_room', { conversation_id });
    expect((await join(recSock)).status).toBe('joined');
    expect((await join(candSock)).status).toBe('joined');
    expect((await join(otherSock)).status).toBe('error'); // não participa

    const got = new Promise<Record<string, unknown>>((res) => candSock.once('new_message', res));
    const leaked = vi_fn();
    otherSock.on('new_message', leaked.fn);

    const ack = await recSock.emitWithAck('send_message', { conversation_id, message: 'via socket', sender_id: 999 });
    expect(ack.status).toBe('sent');
    const msg = await got;
    expect(msg).toMatchObject({ message: 'via socket', sender_name: 'recChat', conversation_id });
    expect(msg.sender_id).not.toBe(999); // remetente vem do token, não do cliente

    const viaRest = new Promise<Record<string, unknown>>((res) => recSock.once('new_message', res));
    await request(url).post(`/chat/conversations/${conversation_id}/messages`).set(bearer(cand)).send({ message: 'via REST' });
    expect((await viaRest).message).toBe('via REST');

    await new Promise((r) => setTimeout(r, 100));
    expect(leaked.calls).toBe(0);
  });
});

function vi_fn() {
  const state = { calls: 0, fn: () => { state.calls++; } };
  return state;
}
