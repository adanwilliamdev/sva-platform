package com.sva.config;

import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuração da aplicação (prefixo {@code sva}), lida de application.yml / variáveis de ambiente. */
@ConfigurationProperties(prefix = "sva")
public record SvaProperties(
        String environment,
        String secretKey,
        int accessTokenExpireMinutes,
        int bcryptRounds,
        List<String> allowedOrigins,
        Path uploadDir,
        int maxUploadSizeMb,
        List<String> allowedResumeExtensions,
        String rateLimitLogin,
        String rateLimitDefault,
        boolean notificationsEnabled,
        String notificationTimezone,
        Smtp smtp,
        boolean runSeed) {

    public static final String DEFAULT_SECRET = "troque_por_um_segredo_forte_e_unico";
    /** HS256 exige chave de pelo menos 256 bits. */
    public static final int MIN_SECRET_LENGTH = 32;

    public record Smtp(String host, int port, String user, String password, String from) {
        public boolean enabled() {
            return host != null && !host.isBlank();
        }
    }

    public SvaProperties {
        environment = environment == null || environment.isBlank() ? "development" : environment;
        if (!List.of("development", "test", "production").contains(environment)) {
            throw new IllegalStateException("ENVIRONMENT inválido: " + environment);
        }
        // Recusa subir em produção com a chave JWT padrão (que é pública no repositório).
        if ("production".equals(environment) && DEFAULT_SECRET.equals(secretKey)) {
            throw new IllegalStateException(
                    "SECRET_KEY padrão detectada em produção. Defina um SECRET_KEY forte e único.");
        }
        if (secretKey == null || secretKey.length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException(
                    "SECRET_KEY deve ter pelo menos " + MIN_SECRET_LENGTH + " caracteres (openssl rand -hex 32).");
        }
        allowedOrigins = allowedOrigins == null ? List.of() : allowedOrigins.stream()
                .map(String::strip).filter(s -> !s.isEmpty()).toList();
        allowedResumeExtensions = (allowedResumeExtensions == null ? List.<String>of() : allowedResumeExtensions)
                .stream().map(String::strip).filter(s -> !s.isEmpty())
                .map(e -> e.toLowerCase().startsWith(".") ? e.toLowerCase() : "." + e.toLowerCase())
                .toList();
        RateLimit.parse(rateLimitLogin); // falha cedo se o formato for inválido
        RateLimit.parse(rateLimitDefault);
    }

    public RateLimit loginLimit() {
        return RateLimit.parse(rateLimitLogin);
    }

    public RateLimit defaultLimit() {
        return RateLimit.parse(rateLimitDefault);
    }

    public long maxUploadBytes() {
        return (long) maxUploadSizeMb * 1024 * 1024;
    }
}
