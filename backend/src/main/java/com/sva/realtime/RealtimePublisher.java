package com.sva.realtime;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Collection;
import java.util.LinkedHashSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Publica eventos em tempo real no canal de cada usuário ({@code sva:user:<id>}).
 *
 * <p>Qualquer instância da API recebe o evento via Pub/Sub e o entrega aos WebSockets desse usuário
 * conectados <em>nela</em> (ver {@link ConnectionManager}).
 */
@Component
public class RealtimePublisher {

    public static final String CHANNEL_PREFIX = "sva:user:";
    private static final Logger log = LoggerFactory.getLogger(RealtimePublisher.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public RealtimePublisher(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    public static String userChannel(int userId) {
        return CHANNEL_PREFIX + userId;
    }

    /** Publica {@code event} para todos os usuários. Falhas do Redis são logadas, nunca propagadas. */
    public void publishToUsers(Collection<Integer> userIds, JsonNode event) {
        try {
            String payload = mapper.writeValueAsString(event);
            for (Integer userId : new LinkedHashSet<>(userIds)) {
                redis.convertAndSend(userChannel(userId), payload);
            }
        } catch (Exception e) {
            log.warn("Não foi possível publicar evento em tempo real (Redis indisponível)", e);
        }
    }
}
