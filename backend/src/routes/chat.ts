import { Router } from 'express';
import { z } from 'zod';
import type { Db } from '../db.js';
import { nowIso } from '../db.js';
import { currentUser, requireAuth } from '../middleware/auth.js';
import { emitNewMessage } from '../realtime.js';
import { forbidden, notFound, parse } from '../utils/errors.js';
import { intParam } from '../utils/http.js';
import { iso, serializeMessage } from '../utils/serializers.js';

const startSchema = z.object({ candidate_id: z.number().int().positive().optional() }).optional();
const messageSchema = z.object({ message: z.string().trim().min(1).max(5000) });

export function chatRouter(db: Db): Router {
  const router = Router();
  const auth = requireAuth(db);

  /** Carrega a conversa e garante que o usuário é um dos participantes. */
  async function getParticipantConversation(conversationId: number, userId: number) {
    const conversation = await db.selectFrom('conversations').selectAll().where('id', '=', conversationId).executeTakeFirst();
    if (!conversation) throw notFound('Conversation not found');
    if (conversation.candidate_id !== userId && conversation.recruiter_id !== userId) throw forbidden();
    return conversation;
  }

  // Inicia (ou reaproveita) a conversa entre o recrutador dono da vaga e um candidato.
  // Body opcional { candidate_id }: sem ele, usa o primeiro candidato da vaga (comportamento original).
  router.post('/conversations/:jobId/start', auth, async (req, res) => {
    const user = currentUser(req);
    const jobId = intParam(req.params.jobId, 'job_id');
    const body = parse(startSchema, req.body);

    const job = await db.selectFrom('jobs').selectAll().where('id', '=', jobId).executeTakeFirst();
    if (!job) throw notFound('Job not found');
    if (user.user_type !== 'recruiter') throw forbidden('Only recruiters can start conversations');
    if (user.id !== job.recruiter_id) throw forbidden('You are not the owner of this job');

    let applicationQuery = db.selectFrom('applications').select('candidate_id').where('job_id', '=', jobId);
    if (body?.candidate_id) applicationQuery = applicationQuery.where('candidate_id', '=', body.candidate_id);
    const application = await applicationQuery.orderBy('id').executeTakeFirst();
    if (!application) throw notFound('No candidate found for this job');

    const existing = await db
      .selectFrom('conversations')
      .select('id')
      .where('job_id', '=', jobId)
      .where('candidate_id', '=', application.candidate_id)
      .where('recruiter_id', '=', user.id)
      .executeTakeFirst();
    if (existing) {
      res.json({ conversation_id: existing.id, message: 'Conversa já existe' });
      return;
    }

    const conversation = await db
      .insertInto('conversations')
      .values({
        job_id: jobId,
        candidate_id: application.candidate_id,
        recruiter_id: user.id,
        created_at: nowIso(),
        updated_at: null,
      })
      .returning('id')
      .executeTakeFirstOrThrow();

    res.json({ conversation_id: conversation.id, message: 'Conversa iniciada' });
  });

  router.get('/conversations', auth, async (req, res) => {
    const user = currentUser(req);
    const column = user.user_type === 'recruiter' ? 'recruiter_id' : 'candidate_id';

    const conversations = await db
      .selectFrom('conversations')
      .innerJoin('jobs', 'jobs.id', 'conversations.job_id')
      .innerJoin('users as candidate', 'candidate.id', 'conversations.candidate_id')
      .innerJoin('users as recruiter', 'recruiter.id', 'conversations.recruiter_id')
      .select([
        'conversations.id',
        'conversations.job_id',
        'conversations.candidate_id',
        'conversations.recruiter_id',
        'conversations.created_at',
        'jobs.title as job_title',
        'candidate.full_name as candidate_name',
        'recruiter.full_name as recruiter_name',
      ])
      .where(`conversations.${column}`, '=', user.id)
      .orderBy('conversations.id')
      .execute();

    const result = [];
    for (const conv of conversations) {
      const last = await db
        .selectFrom('messages')
        .select(['message', 'created_at'])
        .where('conversation_id', '=', conv.id)
        .orderBy('created_at', 'desc')
        .orderBy('id', 'desc')
        .executeTakeFirst();

      const unread = await db
        .selectFrom('messages')
        .select((eb) => eb.fn.countAll<number | string>().as('total'))
        .where('conversation_id', '=', conv.id)
        .where('sender_id', '!=', user.id)
        .where('is_read', '=', 0)
        .executeTakeFirstOrThrow();

      result.push({
        id: conv.id,
        job_id: conv.job_id,
        job_title: conv.job_title,
        candidate_id: conv.candidate_id,
        candidate_name: conv.candidate_name,
        recruiter_id: conv.recruiter_id,
        recruiter_name: conv.recruiter_name,
        last_message: last?.message ?? null,
        last_message_time: iso(last?.created_at),
        unread_count: Number(unread.total),
        created_at: iso(conv.created_at),
      });
    }

    res.json(result);
  });

  router.get('/conversations/:id/messages', auth, async (req, res) => {
    const user = currentUser(req);
    const conversationId = intParam(req.params.id, 'conversation_id');
    await getParticipantConversation(conversationId, user.id);

    // Abrir a conversa marca as mensagens recebidas como lidas
    await db
      .updateTable('messages')
      .set({ is_read: 1 })
      .where('conversation_id', '=', conversationId)
      .where('sender_id', '!=', user.id)
      .where('is_read', '=', 0)
      .execute();

    const messages = await db
      .selectFrom('messages')
      .selectAll()
      .where('conversation_id', '=', conversationId)
      .orderBy('created_at')
      .orderBy('id')
      .execute();

    res.json(messages.map(serializeMessage));
  });

  router.post('/conversations/:id/messages', auth, async (req, res) => {
    const user = currentUser(req);
    const conversationId = intParam(req.params.id, 'conversation_id');
    const { message } = parse(messageSchema, req.body);
    await getParticipantConversation(conversationId, user.id);

    const saved = await db
      .insertInto('messages')
      .values({ conversation_id: conversationId, sender_id: user.id, message, is_read: 0, created_at: nowIso() })
      .returningAll()
      .executeTakeFirstOrThrow();

    const payload = serializeMessage(saved);
    emitNewMessage({ ...payload, sender_name: user.full_name, created_at: payload.created_at });

    res.json(payload);
  });

  return router;
}
