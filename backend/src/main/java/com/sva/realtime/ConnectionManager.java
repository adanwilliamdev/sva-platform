package com.sva.realtime;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/**
 * WebSockets locais + assinatura Redis Pub/Sub ({@code sva:user:*}).
 *
 * <p>Como o canal é do usuário (e não da conversa), não existe "entrar na sala": cada um recebe só o que
 * é seu, e conversas novas passam a chegar sem nenhuma inscrição extra. O
 * {@link RedisMessageListenerContainer} reconecta sozinho se o Redis cair.
 */
@Component
public class ConnectionManager implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(ConnectionManager.class);

    private final Map<Integer, Set<WebSocketSession>> connections = new ConcurrentHashMap<>();

    public ConnectionManager(RedisMessageListenerContainer container) {
        container.addMessageListener(this, new PatternTopic(RealtimePublisher.CHANNEL_PREFIX + "*"));
    }

    public void connect(int userId, WebSocketSession session) {
        connections.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void disconnect(int userId, WebSocketSession session) {
        connections.computeIfPresent(userId, (k, sessions) -> {
            sessions.remove(session);
            return sessions.isEmpty() ? null : sessions;
        });
    }

    public int connectionCount() {
        return connections.values().stream().mapToInt(Set::size).sum();
    }

    public int connectionCount(int userId) {
        Set<WebSocketSession> sessions = connections.get(userId);
        return sessions == null ? 0 : sessions.size();
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String channel = new String(message.getChannel());
        int userId;
        try {
            userId = Integer.parseInt(channel.substring(RealtimePublisher.CHANNEL_PREFIX.length()));
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            return;
        }
        Set<WebSocketSession> sessions = connections.get(userId);
        if (sessions == null) {
            return;
        }
        TextMessage text = new TextMessage(new String(message.getBody(), java.nio.charset.StandardCharsets.UTF_8));
        for (WebSocketSession session : sessions) {
            try {
                session.sendMessage(text); // sessões são decoradas (envio serializado, com timeout)
            } catch (IOException | RuntimeException e) { // cliente lento/desconectado: descarta (ele reconecta sozinho)
                log.debug("Descartando WebSocket de {}: {}", userId, e.toString());
                disconnect(userId, session);
                try {
                    session.close(CloseStatus.SESSION_NOT_RELIABLE);
                } catch (IOException | RuntimeException ignored) {
                    // já estava fechado
                }
            }
        }
    }
}
