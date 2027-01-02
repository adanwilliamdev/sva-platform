package sva.service;

import java.util.List;
import sva.db.Db;
import sva.db.Model.*;
import sva.db.Store;

public final class ChatService {
    public static final int MAX_MESSAGE_LENGTH = 5000;
    private final Store store;

    public ChatService(Store store) {
        this.store = store;
    }

    /** Devolve o id da conversa (criada ou já existente). */
    public int start(User user, int jobId, Integer candidateFilter) {
        Job job = store.job(jobId).orElseThrow(() -> ApiException.notFound("Vaga não encontrada"));
        if (!user.isRecruiter()) {
            throw ApiException.forbidden("Apenas recrutadores podem iniciar conversas");
        }
        if (user.id() != job.recruiterId()) {
            throw ApiException.forbidden("Esta vaga pertence a outro recrutador");
        }
        int candidateId = store.firstCandidateOfJob(jobId, candidateFilter)
                .orElseThrow(() -> ApiException.notFound("Nenhum candidato encontrado para esta vaga"));
        return store.conversation(jobId, candidateId, user.id()).map(Conversation::id).orElseGet(() -> {
            try {
                return store.insertConversation(jobId, candidateId, user.id()).id();
            } catch (RuntimeException e) {
                if (Db.isIntegrityViolation(e)) {
                    return store.conversation(jobId, candidateId, user.id()).orElseThrow(() -> e).id();
                }
                throw e;
            }
        });
    }

    public List<ConversationView> list(User user) { return store.conversationsOf(user.id(), user.isRecruiter()); }

    public Conversation participantConversation(int id, int userId) {
        Conversation c = store.conversation(id).orElseThrow(() -> ApiException.notFound("Conversa não encontrada"));
        if (userId != c.candidateId() && userId != c.recruiterId()) {
            throw ApiException.forbidden("Você não tem permissão para esta ação");
        }
        return c;
    }

    public static final int PAGE_SIZE = 50;

    /** Um trecho da conversa; {@code olderThan} é o cursor para as anteriores (0 se não houver). */
    public record Slice(List<Message> messages, int olderThan) {}

    /** Lê as mensagens anteriores a {@code before} (nulo: as mais recentes) e marca as recebidas como lidas. */
    public Slice open(int conversationId, User user, Integer before) {
        participantConversation(conversationId, user.id());
        store.markRead(conversationId, user.id());
        List<Message> found = store.messages(conversationId, before == null ? Integer.MAX_VALUE : before, PAGE_SIZE + 1);
        if (found.size() <= PAGE_SIZE) {
            return new Slice(found, 0);
        }
        List<Message> page = found.subList(1, found.size());
        return new Slice(page, page.get(0).id());
    }

    public Message send(int conversationId, User sender, String text) {
        Conversation c = participantConversation(conversationId, sender.id());
        String clean = text == null ? "" : text.strip();
        if (clean.isEmpty()) {
            throw ApiException.unprocessable("Escreva uma mensagem");
        }
        if (clean.length() > MAX_MESSAGE_LENGTH) {
            throw ApiException.unprocessable("A mensagem pode ter até " + MAX_MESSAGE_LENGTH + " caracteres");
        }
        int other = sender.id() == c.candidateId() ? c.recruiterId() : c.candidateId();
        if (!store.userById(other).map(User::active).orElse(false)) {
            throw ApiException.conflict("Esta conta foi encerrada e não recebe mais mensagens.");
        }
        return store.insertMessage(c.id(), sender.id(), clean);
    }

    public long unread(User user) { return store.unreadCount(user.id()); }
}
