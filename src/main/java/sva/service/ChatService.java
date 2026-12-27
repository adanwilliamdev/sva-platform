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

    /** Lê as mensagens e marca as recebidas como lidas. */
    public List<Message> open(int conversationId, User user) {
        participantConversation(conversationId, user.id());
        store.markRead(conversationId, user.id());
        return store.messages(conversationId);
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
        return store.insertMessage(c.id(), sender.id(), clean);
    }

    public long unread(User user) { return store.unreadCount(user.id()); }
}
