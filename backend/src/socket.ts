import type { Server as HttpServer } from 'node:http';
import { Server } from 'socket.io';
import { z } from 'zod';
import { config } from './config.js';
import { nowIso, type Db } from './db.js';
import { userFromToken, type AuthUser } from './middleware/auth.js';
import { emitNewMessage, setIo } from './realtime.js';
import { iso } from './utils/serializers.js';

interface SocketData {
  user: AuthUser;
}

type Ack = (response: Record<string, unknown>) => void;

const joinSchema = z.object({ conversation_id: z.number().int().positive() });
const sendSchema = z.object({
  conversation_id: z.number().int().positive(),
  message: z.string().trim().min(1).max(5000),
});

/**
 * Chat em tempo real (Socket.IO) no mesmo servidor HTTP da API.
 *
 * Diferente da versão original, a conexão exige o JWT (`auth: { token }`) e o remetente
 * é sempre o usuário autenticado - o cliente não pode mais informar `sender_id` nem
 * entrar em conversas de terceiros.
 */
export function attachSocket(httpServer: HttpServer, db: Db): Server {
  const io = new Server<Record<string, never>, Record<string, never>, Record<string, never>, SocketData>(httpServer, {
    path: '/socket.io/',
    cors: { origin: config.allowedOrigins, credentials: true },
  });

  io.use(async (socket, next) => {
    const auth = socket.handshake.auth as { token?: unknown } | undefined;
    const header = socket.handshake.headers.authorization;
    const token = typeof auth?.token === 'string' ? auth.token : header?.replace(/^Bearer\s+/i, '');

    const user = await userFromToken(db, token);
    if (!user) {
      next(new Error('unauthorized'));
      return;
    }
    socket.data.user = user;
    next();
  });

  async function isParticipant(conversationId: number, userId: number) {
    const conversation = await db.selectFrom('conversations').select(['candidate_id', 'recruiter_id']).where('id', '=', conversationId).executeTakeFirst();
    return Boolean(conversation && (conversation.candidate_id === userId || conversation.recruiter_id === userId));
  }

  io.on('connection', (socket) => {
    const user = socket.data.user;

    socket.on('join_room', async (data: unknown, ack?: Ack) => {
      const parsed = joinSchema.safeParse(data);
      if (!parsed.success) return ack?.({ status: 'error', detail: 'conversation_id inválido' });

      if (!(await isParticipant(parsed.data.conversation_id, user.id))) {
        return ack?.({ status: 'error', detail: 'Not authorized' });
      }
      await socket.join(String(parsed.data.conversation_id));
      return ack?.({ status: 'joined', conversation_id: parsed.data.conversation_id });
    });

    socket.on('send_message', async (data: unknown, ack?: Ack) => {
      try {
        const parsed = sendSchema.safeParse(data);
        if (!parsed.success) return ack?.({ status: 'error', detail: 'Mensagem inválida' });
        const { conversation_id, message } = parsed.data;

        if (!(await isParticipant(conversation_id, user.id))) {
          return ack?.({ status: 'error', detail: 'Not authorized' });
        }

        const saved = await db
          .insertInto('messages')
          .values({ conversation_id, sender_id: user.id, message, is_read: 0, created_at: nowIso() })
          .returningAll()
          .executeTakeFirstOrThrow();

        emitNewMessage({
          id: saved.id,
          conversation_id,
          sender_id: user.id,
          sender_name: user.full_name,
          message,
          created_at: iso(saved.created_at),
          is_read: false,
        });
        return ack?.({ status: 'sent', id: saved.id });
      } catch (err) {
        console.error('❌ Erro ao enviar mensagem:', err);
        return ack?.({ status: 'error', detail: 'Erro ao enviar mensagem' });
      }
    });
  });

  setIo(io);
  return io;
}
