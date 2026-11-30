package com.sva.web;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;

    public HealthController(JdbcTemplate jdbc, StringRedisTemplate redis) {
        this.jdbc = jdbc;
        this.redis = redis;
    }

    @GetMapping("/")
    public Map<String, String> root() {
        return Map.of("message", "Welcome to SVA - Sua Vaga Aqui API");
    }

    /** Liveness: o processo está de pé. */
    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "healthy");
    }

    /** Readiness: PostgreSQL e Redis respondem. */
    @GetMapping("/health/ready")
    public ResponseEntity<Map<String, Object>> ready() {
        Map<String, String> checks = new LinkedHashMap<>();
        checks.put("database", check(() -> jdbc.queryForObject("SELECT 1", Integer.class)));
        checks.put("redis", check(() -> redis.execute((org.springframework.data.redis.core.RedisCallback<String>) c -> c.ping())));

        boolean healthy = checks.values().stream().allMatch("ok"::equals);
        Map<String, Object> body = Map.of("status", healthy ? "healthy" : "unhealthy", "checks", checks);
        return ResponseEntity.status(healthy ? 200 : 503).body(body);
    }

    private static String check(Runnable probe) {
        try {
            probe.run();
            return "ok";
        } catch (RuntimeException e) {
            return "error";
        }
    }
}
