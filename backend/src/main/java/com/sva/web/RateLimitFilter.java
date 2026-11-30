package com.sva.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sva.config.RateLimit;
import com.sva.config.SvaProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rate limiting por IP com Redis (janela fixa, atômico via Lua).
 *
 * <p>O estado fica no Redis, então o limite vale para todas as instâncias da API. Se o Redis estiver
 * fora do ar o limitador falha "aberto" (registra o aviso e deixa a requisição passar) para não
 * derrubar a API inteira.
 *
 * <p>Aplica o limite padrão às rotas de negócio (auth, resumes, jobs, applications, chat,
 * interviews, analytics) e, adicionalmente, o limite de login em {@code POST /auth/login} e
 * {@code POST /auth/token}. Health checks, WebSocket, documentação e a raiz nunca são limitados.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final String PREFIX = "sva:rl";
    private static final List<String> LIMITED_PREFIXES =
            List.of("/auth", "/resumes", "/jobs", "/applications", "/chat", "/interviews", "/analytics");

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final DefaultRedisScript<List> INCR_SCRIPT = new DefaultRedisScript<>("""
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then
              redis.call('EXPIRE', KEYS[1], ARGV[1])
            end
            return {current, redis.call('TTL', KEYS[1])}
            """, List.class);

    private final StringRedisTemplate redis;
    private final SvaProperties props;
    private final ObjectMapper mapper;

    public RateLimitFilter(StringRedisTemplate redis, SvaProperties props, ObjectMapper mapper) {
        this.redis = redis;
        this.props = props;
        this.mapper = mapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equals(request.getMethod())) { // preflight CORS
            return true;
        }
        String path = request.getRequestURI();
        return LIMITED_PREFIXES.stream().noneMatch(p -> path.equals(p) || path.startsWith(p + "/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String ip = request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
        if (!allowed(response, "default", ip, props.defaultLimit())) {
            return;
        }
        String path = request.getRequestURI();
        boolean login = "POST".equals(request.getMethod()) && (path.equals("/auth/login") || path.equals("/auth/token"));
        if (login && !allowed(response, "login", ip, props.loginLimit())) {
            return;
        }
        chain.doFilter(request, response);
    }

    /** Registra a requisição; devolve {@code false} (já respondendo 429) quando o limite foi excedido. */
    @SuppressWarnings("unchecked")
    private boolean allowed(HttpServletResponse response, String scope, String ip, RateLimit rate) throws IOException {
        List<Long> result;
        try {
            result = redis.execute(INCR_SCRIPT, List.of(PREFIX + ":" + scope + ":" + ip),
                    String.valueOf(rate.windowSeconds()));
        } catch (RuntimeException e) {
            log.warn("Redis indisponível: rate limit '{}' ignorado", scope, e);
            return true;
        }
        if (result == null || result.size() < 2) {
            return true;
        }
        long current = result.get(0);
        long ttl = Math.max(result.get(1), 1);
        if (current <= rate.limit()) {
            return true;
        }
        response.setStatus(429);
        response.setHeader("Retry-After", String.valueOf(ttl));
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        mapper.writeValue(response.getOutputStream(), Map.of("detail", "Rate limit exceeded: " + rate.description()));
        return false;
    }
}
