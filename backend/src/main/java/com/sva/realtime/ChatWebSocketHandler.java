package com.sva.realtime;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sva.config.SvaProperties;
import com.sva.domain.Conversation;
import com.sva.domain.User;
import com.sva.dto.ChatDtos;
import com.sva.repository.ConversationRepository;
import com.sva.repository.UserRepository;
import com.sva.security.JwtService;
import com.sva.service.ChatService;
import io.jsonwebtoken.Claims;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * WebSocket do chat ({@code /ws}).
 *
 * <p>Protocolo (JSON, uma mensagem por frame):
 * <pre>
 * cliente → servidor   {"type": "auth", "token": "&lt;jwt&gt;"}                     (1ª mensagem, obrigatória)
 * servidor → cliente   {"type": "ready", "user_id": 1}
 * cliente → servidor   {"type": "send_message", "conversation_id": 7, "message": "Olá", "request_id": "x"}
 * servidor → cliente   {"type": "ack", "request_id": "x", "id": 42}
 * servidor → cliente   {"type": "new_message", "id": 42, "conversation_id": 7, "sender_id": 1,
 *                       "sender_name": "...", "message": "Olá", "is_read": false, "created_at": "..."}
 * cliente → servidor   {"type": "ping"}      servidor → cliente   {"type": "pong"}
 * servidor → cliente   {"type": "error", "detail": "...", "request_id": "x"}
 * </pre>
 *
 * <p>O token vai na primeira mensagem (e não na URL) para não vazar em logs de acesso/proxy. A conexão é
 * encerrada quando o token expira. Códigos de fechamento: 4401 (não autenticado / token expirado), 4403
 * (origem não permitida), 4408 (tempo esgotado para autenticar).
 */
@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(ChatWebSocketHandler.class);

    static final int AUTH_TIMEOUT_SECONDS = 10;
    static final int MAX_FRAME_CHARS = 16 * 1024;
    static final int SEND_LIMIT = 30;                 // mensagens…
    static final long SEND_WINDOW_NANOS = TimeUnit.SECONDS.toNanos(10); // …por janela deslizante, por conexão
    static final int SEND_TIME_LIMIT_MS = 5_000;
    static final int SEND_BUFFER_LIMIT_BYTES = 512 * 1024;

    static final CloseStatus UNAUTHORIZED = new CloseStatus(4401);
    static final CloseStatus FORBIDDEN_ORIGIN = new CloseStatus(4403);
    static final CloseStatus AUTH_TIMEOUT = new CloseStatus(4408);

    private static final String STATE = "sva.state";

    private final SvaProperties props;
    private final JwtService jwt;
    private final UserRepository users;
    private final ConversationRepository conversations;
    private final ChatService chat;
    private final ConnectionManager manager;
    private final ObjectMapper mapper;
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "ws-timeouts");
                t.setDaemon(true);
                return t;
            });

    public ChatWebSocketHandler(SvaProperties props, JwtService jwt, UserRepository users,
                                ConversationRepository conversations, ChatService chat, ConnectionManager manager,
                                ObjectMapper mapper) {
        this.props = props;
        this.jwt = jwt;
        this.users = users;
        this.conversations = conversations;
        this.chat = chat;
        this.manager = manager;
        this.mapper = mapper;
    }

    @PreDestroy
    void shutdown() {
        scheduler.shutdownNow();
    }

    /** Estado de uma conexão (acessado só pela thread que trata os frames dela e pelos timers). */
    private static final class State {
        final ConcurrentWebSocketSessionDecorator session;
        volatile boolean authenticated;
        volatile int userId;
        volatile ScheduledFuture<?> authTimeout;
        volatile ScheduledFuture<?> expiry;
        final Deque<Long> sendHits = new ArrayDeque<>();

        State(ConcurrentWebSocketSessionDecorator session) {
            this.session = session;
        }

        /** Janela deslizante: no máximo {@code SEND_LIMIT} envios em {@code SEND_WINDOW_NANOS}. */
        boolean allowSend() {
            long now = System.nanoTime();
            while (!sendHits.isEmpty() && now - sendHits.peekFirst() > SEND_WINDOW_NANOS) {
                sendHits.pollFirst();
            }
            if (sendHits.size() >= SEND_LIMIT) {
                return false;
            }
            sendHits.addLast(now);
            return true;
        }
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession raw) throws Exception {
        var session = new ConcurrentWebSocketSessionDecorator(raw, SEND_TIME_LIMIT_MS, SEND_BUFFER_LIMIT_BYTES);
        State state = new State(session);
        raw.getAttributes().put(STATE, state);

        String origin = raw.getHandshakeHeaders().getOrigin();
        if (origin != null && !props.allowedOrigins().contains(origin)) {
            session.close(FORBIDDEN_ORIGIN);
            return;
        }
        state.authTimeout = scheduler.schedule(() -> {
            if (!state.authenticated) {
                closeQuietly(session, AUTH_TIMEOUT);
            }
        }, AUTH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    @Override
    protected void handleTextMessage(WebSocketSession raw, TextMessage message) throws Exception {
        State state = (State) raw.getAttributes().get(STATE);
        if (state == null) {
            return;
        }
        JsonNode data = parse(message.getPayload());

        if (!state.authenticated) {
            authenticate(state, data);
            return;
        }
        if (data == null) {
            send(state.session, error("Mensagem inválida", null, false));
            return;
        }
        String kind = data.path("type").isTextual() ? data.get("type").asText() : null;
        if ("ping".equals(kind)) {
            send(state.session, mapper.createObjectNode().put("type", "pong"));
        } else if ("send_message".equals(kind)) {
            handleSend(state, data);
        } else {
            send(state.session, error("Tipo de mensagem desconhecido", null, false));
        }
    }

    /** 1) autenticação pela primeira mensagem. */
    private void authenticate(State state, JsonNode first) {
        String token = first != null && first.path("type").isTextual() && "auth".equals(first.get("type").asText())
                && first.path("token").isTextual() ? first.get("token").asText() : null;
        Optional<Claims> claims = jwt.decode(token);
        Optional<User> user = claims.flatMap(c -> users.findByUsername(c.getSubject())).filter(User::isActive);
        if (user.isEmpty()) {
            closeQuietly(state.session, UNAUTHORIZED);
            return;
        }

        state.userId = user.get().getId();
        state.authenticated = true;
        if (state.authTimeout != null) {
            state.authTimeout.cancel(false);
        }
        manager.connect(state.userId, state.session);

        long remainingMs = Duration.between(Instant.now(), claims.get().getExpiration().toInstant()).toMillis();
        state.expiry = scheduler.schedule(
                () -> closeQuietly(state.session, new CloseStatus(4401, "token expired")),
                Math.max(remainingMs, 0), TimeUnit.MILLISECONDS);

        send(state.session, mapper.createObjectNode().put("type", "ready").put("user_id", state.userId));
    }

    private void handleSend(State state, JsonNode data) {
        String requestId = data.path("request_id").isTextual() ? data.get("request_id").asText() : null;

        if (!state.allowSend()) {
            send(state.session, error("Muitas mensagens em pouco tempo", requestId, true));
            return;
        }

        JsonNode conversationNode = data.get("conversation_id");
        String text = data.path("message").isTextual() ? data.get("message").asText().strip() : null;
        boolean validId = conversationNode != null && conversationNode.isIntegralNumber() && conversationNode.canConvertToInt()
                && conversationNode.asInt() > 0;
        if (!validId || text == null || text.isEmpty() || text.length() > ChatDtos.MAX_MESSAGE_LENGTH) {
            send(state.session, error("Mensagem inválida", requestId, true));
            return;
        }

        try {
            User sender = users.findById(state.userId).filter(User::isActive).orElse(null);
            Conversation conversation = conversations.findById(conversationNode.asInt()).orElse(null);
            if (sender == null || conversation == null
                    || (state.userId != conversation.getCandidateId() && state.userId != conversation.getRecruiterId())) {
                send(state.session, error("Not authorized", requestId, true));
                return;
            }
            var saved = chat.sendMessage(conversation, sender, text);
            ObjectNode ack = mapper.createObjectNode().put("type", "ack");
            ack.put("request_id", requestId);
            ack.put("id", saved.getId());
            send(state.session, ack);
        } catch (RuntimeException e) {
            log.error("Erro ao enviar mensagem pelo WebSocket", e);
            send(state.session, error("Erro ao enviar mensagem", requestId, true));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession raw, CloseStatus status) {
        Object attr = raw.getAttributes().get(STATE);
        if (attr instanceof State state) {
            cancel(state.authTimeout);
            cancel(state.expiry);
            if (state.authenticated) {
                manager.disconnect(state.userId, state.session);
            }
        }
    }

    @Override
    public void handleTransportError(WebSocketSession raw, Throwable exception) {
        log.debug("Erro de transporte no WebSocket", exception);
    }

    // --- helpers ---------------------------------------------------------------------------------

    /** JSON do frame; {@code null} se for grande demais, inválido ou não for um objeto. */
    private JsonNode parse(String raw) {
        if (raw.length() > MAX_FRAME_CHARS) {
            return null;
        }
        try {
            JsonNode node = mapper.readTree(raw);
            return node != null && node.isObject() ? node : null;
        } catch (IOException e) {
            return null;
        }
    }

    private ObjectNode error(String detail, String requestId, boolean withRequestId) {
        ObjectNode node = mapper.createObjectNode().put("type", "error").put("detail", detail);
        if (withRequestId) {
            node.put("request_id", requestId);
        }
        return node;
    }

    private void send(WebSocketSession session, JsonNode payload) {
        try {
            session.sendMessage(new TextMessage(mapper.writeValueAsString(payload)));
        } catch (IOException | RuntimeException e) {
            log.debug("Falha ao enviar frame: {}", e.toString());
        }
    }

    private static void closeQuietly(WebSocketSession session, CloseStatus status) {
        try {
            session.close(status);
        } catch (IOException | RuntimeException e) {
            log.debug("Falha ao fechar WebSocket: {}", e.toString());
        }
    }

    private static void cancel(ScheduledFuture<?> future) {
        if (future != null) {
            future.cancel(false);
        }
    }
}
