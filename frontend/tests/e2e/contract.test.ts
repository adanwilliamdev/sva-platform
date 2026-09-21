/**
 * Teste de contrato frontend ↔ backend. Roda só com a API no ar:
 *   E2E_API_URL=http://localhost:8000 npm test
 * Usa o mesmo cliente HTTP e o mesmo ChatSocket da aplicação.
 */
import { readFileSync } from 'node:fs';
import path from 'node:path';

import { describe, expect, it } from 'vitest';

import { authApi } from '@/api/auth';
import { api } from '@/lib/api-client';
import { ChatSocket, type NewMessageEvent } from '@/lib/chat-socket';
import { linesToJsonList, toJsonList } from '@/lib/format';
import { tokenStore } from '@/lib/token';
import type {
  Application,
  Conversation,
  Interview,
  Job,
  JobApplication,
  Message,
  MyApplication,
  RecruiterAnalytics,
  Resume,
  User,
} from '@/types';

const API = process.env.E2E_API_URL;
const WS = process.env.E2E_WS_URL ?? `${API?.replace(/^http/, 'ws')}/ws`;
const PDF = path.resolve(__dirname, '../../../backend/tests/fixtures/curriculo.pdf');

/** Executa `fn` autenticado como `token` (o cliente lê o token do storage). */
async function as<T>(token: string, fn: () => Promise<T>): Promise<T> {
  tokenStore.set(token);
  try {
    return await fn();
  } finally {
    tokenStore.clear();
  }
}

async function signUp(username: string, user_type: 'candidate' | 'recruiter') {
  const user = await authApi.register({ email: `${username}@teste.com`, username, full_name: `Fulano ${username}`, password: 'senha123', user_type });
  const { access_token } = await authApi.login(username, 'senha123');
  return { user, token: access_token };
}

describe.skipIf(!API)('contrato frontend ↔ backend', () => {
  it('fluxo completo: vaga → currículo → candidatura → chat em tempo real → entrevista → métricas', async () => {
    const suffix = Date.now().toString(36);
    const rec = await signUp(`rec_${suffix}`, 'recruiter');
    const cand = await signUp(`cand_${suffix}`, 'candidate');

    // --- auth ---
    expect(rec.user).toMatchObject({ user_type: 'recruiter', is_active: true });
    const me = await as(cand.token, () => authApi.me());
    expect(me.id).toBe(cand.user.id);

    // --- vaga (listas como JSON em texto, formato produzido pelos formulários) ---
    const job = await as(rec.token, () =>
      api.post<Job>('/jobs/', {
        title: 'Engenheiro de Dados',
        company: 'Acme',
        description: 'Pipelines com Python e Spark',
        skills_required: toJsonList('Python, Spark, SQL'),
        requirements: linesToJsonList('Python avançado\nSQL'),
      }),
    );
    expect(job.is_active).toBe(true); // booleano (não 0/1)
    expect(new Date(job.created_at).getTime()).not.toBeNaN();

    // --- currículo: multipart com PDF real ---
    const form = new FormData();
    form.append('title', 'CV E2E');
    form.append('skills', toJsonList('Python, SQL')!);
    form.append('file', new Blob([readFileSync(PDF)], { type: 'application/pdf' }), 'curriculo.pdf');
    const resume = await as(cand.token, () => api.post<Resume>('/resumes/', form));
    expect(resume.file_name).toBe('curriculo.pdf');
    expect(resume.raw_text).toContain('Django');

    // --- candidatura + score ---
    const application = await as(cand.token, () => api.post<Application>('/applications/', { job_id: job.id, resume_id: resume.id }));
    expect(application.status).toBe('pending');
    expect(application.compatibility_score).toBeGreaterThan(0);
    await expect(as(cand.token, () => api.post('/applications/', { job_id: job.id, resume_id: resume.id }))).rejects.toMatchObject({ status: 400, detail: 'Already applied' });

    const mine = await as(cand.token, () => api.get<MyApplication[]>('/applications/my'));
    expect(mine[0]).toMatchObject({ job_title: 'Engenheiro de Dados', job_company: 'Acme' });
    const received = await as(rec.token, () => api.get<JobApplication[]>(`/applications/job/${job.id}`));
    expect(received[0]?.candidate_name).toBe(`Fulano cand_${suffix}`);

    // --- recrutador lê o currículo do candidato; outro candidato não ---
    expect((await as(rec.token, () => api.get<Resume>(`/resumes/${resume.id}`))).id).toBe(resume.id);
    const stranger = await signUp(`stranger_${suffix}`, 'candidate');
    await expect(as(stranger.token, () => api.get(`/resumes/${resume.id}`))).rejects.toMatchObject({ status: 403 });
    await expect(as(cand.token, () => api.delete(`/resumes/${resume.id}`))).rejects.toMatchObject({ status: 409 });

    // --- chat: ChatSocket (mesma classe do app) recebe o push do servidor ---
    const conversation = await as(rec.token, () => api.post<{ conversation_id: number }>(`/chat/conversations/${job.id}/start`, { candidate_id: cand.user.id }));
    const received$ = new Promise<NewMessageEvent>((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error('evento new_message não chegou')), 10_000);
      const socket = new ChatSocket({
        url: WS,
        getToken: () => cand.token,
        onStatus: () => undefined,
        onReady: () => {
          // conectado e autenticado: agora o recrutador manda a mensagem (por REST)
          void as(rec.token, () => api.post<Message>(`/chat/conversations/${conversation.conversation_id}/messages`, { message: 'Olá do recrutador' }));
        },
        onMessage: (event) => {
          clearTimeout(timer);
          socket.stop();
          resolve(event);
        },
        onUnauthorized: () => reject(new Error('token recusado pelo WebSocket')),
      });
      socket.start();
    });
    const pushed = await received$;
    expect(pushed).toMatchObject({ type: 'new_message', message: 'Olá do recrutador', sender_id: rec.user.id, conversation_id: conversation.conversation_id });

    const conversations = await as(cand.token, () => api.get<Conversation[]>('/chat/conversations'));
    expect(conversations[0]).toMatchObject({ unread_count: 1, last_message: 'Olá do recrutador', job_title: 'Engenheiro de Dados' });
    const history = await as(cand.token, () => api.get<Message[]>(`/chat/conversations/${conversation.conversation_id}/messages`));
    expect(history.map((m) => m.message)).toEqual(['Olá do recrutador']);
    expect((await as(cand.token, () => api.get<Conversation[]>('/chat/conversations')))[0]?.unread_count).toBe(0);

    // --- status + entrevista (datetime em ISO/UTC, como o formulário envia) ---
    await as(rec.token, () => api.put(`/applications/${application.id}/status`, undefined, { params: { status: 'reviewed' } }));
    const when = new Date(Date.now() + 86_400_000).toISOString();
    const interview = await as(rec.token, () => api.post<Interview>('/interviews/', { application_id: application.id, scheduled_at: when, location: 'https://meet.example.com/x', notes: null }));
    expect(interview).toMatchObject({ status: 'scheduled', job_title: 'Engenheiro de Dados', notes: null });
    expect((await as(cand.token, () => api.get<Interview[]>('/interviews/my')))).toHaveLength(1);

    // --- analytics ---
    const analytics = await as(rec.token, () => api.get<RecruiterAnalytics>('/analytics/recruiter'));
    expect(analytics).toMatchObject({ total_jobs: 1, total_applications: 1 });
    expect(analytics.status_breakdown).toEqual({ pending: 0, reviewed: 1, accepted: 0, rejected: 0 });
    expect(analytics.applications_trend_7d).toHaveLength(7);
    expect(analytics.jobs[0]).toMatchObject({ job_id: job.id, is_active: true, applications: 1 });

    // --- encerrar/reabrir (o frontend envia is_active=0/1) ---
    await as(rec.token, () => api.put(`/jobs/${job.id}`, undefined, { params: { is_active: 0 } }));
    expect((await api.get<Job[]>('/jobs/')).some((j) => j.id === job.id)).toBe(false);
  });

  it('erros: senha errada é 401 com detail; validação vira detail em string', async () => {
    await expect(authApi.login('ninguem', 'errada')).rejects.toMatchObject({ status: 401, detail: 'Incorrect username or password' });
    const error = await api.post('/auth/register', { email: 'x', username: 'u', full_name: 'n', password: '1', user_type: 'candidate' }).catch((e: unknown) => e);
    expect(error).toMatchObject({ status: 422 });
    expect(typeof (error as { detail: unknown }).detail).toBe('string');
  });
});

export type { User };
