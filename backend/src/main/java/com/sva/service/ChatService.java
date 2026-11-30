package com.sva.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sva.domain.Conversation;
import com.sva.domain.Job;
import com.sva.domain.Message;
import com.sva.domain.User;
import com.sva.domain.UserType;
import com.sva.dto.ChatDtos.ConversationOut;
import com.sva.dto.ChatDtos.MessageOut;
import com.sva.dto.ChatDtos.StartConversationOut;
import com.sva.realtime.RealtimePublisher;
import com.sva.repository.ApplicationRepository;
import com.sva.repository.ConversationRepository;
import com.sva.repository.JobRepository;
import com.sva.repository.MessageRepository;
import com.sva.web.ApiException;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/** Regras do chat compartilhadas entre a API REST e o WebSocket. */
@Service
public class ChatService {

    private static final String CONVERSATIONS_SQL = """
            select c.id, c.job_id, j.title, c.candidate_id, cu.full_name, c.recruiter_id, ru.full_name,
                   lm.message, lm.created_at, coalesce(un.total, 0), c.created_at
              from conversations c
              join jobs j on j.id = c.job_id
              join users cu on cu.id = c.candidate_id
              join users ru on ru.id = c.recruiter_id
              left join (select distinct on (conversation_id) conversation_id, message, created_at
                           from messages
                          order by conversation_id, created_at desc, id desc) lm on lm.conversation_id = c.id
              left join (select conversation_id, count(*) as total
                           from messages
                          where sender_id <> :uid and is_read = false
                          group by conversation_id) un on un.conversation_id = c.id
             where c.%s = :uid
             order by coalesce(lm.created_at, c.created_at) desc, c.id desc
            """;

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final JobRepository jobs;
    private final ApplicationRepository applications;
    private final RealtimePublisher publisher;
    private final ObjectMapper mapper;
    private final EntityManager em;

    public ChatService(ConversationRepository conversations, MessageRepository messages, JobRepository jobs,
                       ApplicationRepository applications, RealtimePublisher publisher, ObjectMapper mapper,
                       EntityManager em) {
        this.conversations = conversations;
        this.messages = messages;
        this.jobs = jobs;
        this.applications = applications;
        this.publisher = publisher;
        this.mapper = mapper;
        this.em = em;
    }

    /**
     * Inicia (ou reaproveita) a conversa entre o recrutador dono da vaga e um candidato. Sem
     * {@code candidateId} usa o primeiro candidato da vaga.
     */
    public StartConversationOut start(User user, int jobId, Integer candidateIdFilter) {
        Job job = jobs.findById(jobId).orElseThrow(() -> ApiException.notFound("Job not found"));
        if (user.getUserType() != UserType.RECRUITER) {
            throw ApiException.forbidden("Only recruiters can start conversations");
        }
        if (!user.getId().equals(job.getRecruiterId())) {
            throw ApiException.forbidden("You are not the owner of this job");
        }

        List<Integer> candidates = candidateIdFilter == null
                ? applications.candidateIdsOfJob(jobId, PageRequest.of(0, 1))
                : applications.candidateIdsOfJobFiltered(jobId, candidateIdFilter, PageRequest.of(0, 1));
        if (candidates.isEmpty()) {
            throw ApiException.notFound("No candidate found for this job");
        }
        int candidateId = candidates.get(0);
        int recruiterId = user.getId();

        Optional<Conversation> existing = conversations.findByJobIdAndCandidateIdAndRecruiterId(jobId, candidateId, recruiterId);
        if (existing.isPresent()) {
            return new StartConversationOut(existing.get().getId(), "Conversa já existe");
        }

        Conversation conversation = new Conversation();
        conversation.setJobId(jobId);
        conversation.setCandidateId(candidateId);
        conversation.setRecruiterId(recruiterId);
        try {
            return new StartConversationOut(conversations.saveAndFlush(conversation).getId(), "Conversa iniciada");
        } catch (DataIntegrityViolationException e) {
            // duas requisições simultâneas: a constraint única garante uma só conversa
            return conversations.findByJobIdAndCandidateIdAndRecruiterId(jobId, candidateId, recruiterId)
                    .map(c -> new StartConversationOut(c.getId(), "Conversa já existe"))
                    .orElseThrow(() -> e);
        }
    }

    /** Conversas do usuário, da atividade mais recente à mais antiga (com última mensagem e não lidas). */
    @SuppressWarnings("unchecked")
    public List<ConversationOut> list(User user) {
        String column = user.getUserType() == UserType.RECRUITER ? "recruiter_id" : "candidate_id";
        List<Object[]> rows = em.createNativeQuery(CONVERSATIONS_SQL.formatted(column))
                .setParameter("uid", user.getId())
                .getResultList();
        return rows.stream().map(r -> new ConversationOut(
                ((Number) r[0]).intValue(),
                ((Number) r[1]).intValue(),
                (String) r[2],
                ((Number) r[3]).intValue(),
                (String) r[4],
                ((Number) r[5]).intValue(),
                (String) r[6],
                (String) r[7],
                toInstant(r[8]),
                ((Number) r[9]).longValue(),
                toInstant(r[10]))).toList();
    }

    /** Lista as mensagens e, como efeito, marca as recebidas como lidas. */
    public List<Message> openConversation(int conversationId, User user) {
        getParticipantConversation(conversationId, user.getId());
        messages.markReceivedAsRead(conversationId, user.getId());
        return messages.findByConversationIdOrderByCreatedAtAscIdAsc(conversationId);
    }

    /** Carrega a conversa e garante que o usuário é um dos participantes (404 / 403). */
    public Conversation getParticipantConversation(int conversationId, int userId) {
        Conversation conversation = conversations.findById(conversationId)
                .orElseThrow(() -> ApiException.notFound("Conversation not found"));
        if (userId != conversation.getCandidateId() && userId != conversation.getRecruiterId()) {
            throw ApiException.forbidden("Not authorized");
        }
        return conversation;
    }

    /** Grava a mensagem e a publica em tempo real para os dois participantes. */
    public Message sendMessage(Conversation conversation, User sender, String text) {
        Message message = new Message();
        message.setConversationId(conversation.getId());
        message.setSenderId(sender.getId());
        message.setMessage(text);
        message.setRead(false);
        message = messages.save(message);

        ObjectNode event = mapper.createObjectNode();
        event.put("type", "new_message");
        event.setAll((ObjectNode) mapper.valueToTree(MessageOut.from(message)));
        event.put("sender_name", sender.getFullName());
        publisher.publishToUsers(List.of(conversation.getCandidateId(), conversation.getRecruiterId()), event);
        return message;
    }

    private static Instant toInstant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant i) {
            return i;
        }
        if (value instanceof OffsetDateTime o) {
            return o.toInstant();
        }
        if (value instanceof Timestamp t) {
            return t.toInstant();
        }
        if (value instanceof LocalDateTime l) {
            return l.toInstant(ZoneOffset.UTC);
        }
        throw new IllegalStateException("Tipo de data inesperado: " + value.getClass());
    }
}
