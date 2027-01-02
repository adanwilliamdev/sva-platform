package sva;

import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Configuração lida das variáveis de ambiente (mesmos nomes da versão anterior). */
public record Config(
        String environment, String secretKey, int tokenMinutes, int port,
        String dbUrl, String dbUser, String dbPassword, int dbPoolSize,
        Path uploadDir, int maxUploadMb, List<String> allowedExtensions,
        Rate loginLimit, Rate defaultLimit,
        boolean notificationsEnabled, String notificationTz, Smtp smtp, boolean runSeed, Security security) {

    /** Aprovadores, limites extras de requisição e cota de currículos. */
    public record Security(Set<String> adminEmails, Rate registerLimit, Rate accountLimit, int maxResumesPerUser) {}

    private static final Logger LOG = Logger.getLogger(Config.class.getName());

    public static final String DEFAULT_SECRET = "troque_por_um_segredo_forte_e_unico";

    public record Smtp(String host, int port, String user, String password, String from) {
        public boolean enabled() { return host != null && !host.isBlank(); }
    }

    /** Formato "N/second|minute|hour|day". */
    public record Rate(int limit, int windowSeconds) {
        private static final Pattern FORMAT =
                Pattern.compile("^\\s*(\\d+)\\s*/\\s*(second|minute|hour|day)s?\\s*$", Pattern.CASE_INSENSITIVE);

        public static Rate parse(String spec) {
            Matcher m = FORMAT.matcher(spec == null ? "" : spec);
            if (!m.matches()) {
                throw new IllegalStateException("Formato de rate limit inválido: \"" + spec + "\" (use ex.: 5/minute)");
            }
            int unit = switch (m.group(2).toLowerCase(Locale.ROOT)) {
                case "second" -> 1;
                case "minute" -> 60;
                case "hour" -> 3600;
                default -> 86_400;
            };
            return new Rate(Integer.parseInt(m.group(1)), unit);
        }
    }

    public static Config fromEnv() {
        String env = env("ENVIRONMENT", "development");
        if (!List.of("development", "test", "production").contains(env)) {
            throw new IllegalStateException("ENVIRONMENT inválido: " + env);
        }
        String secret = resolveSecret(env, env("SECRET_KEY", ""));
        List<String> ext = Arrays.stream(env("ALLOWED_RESUME_EXTENSIONS", ".pdf,.docx").split(","))
                .map(s -> s.strip().toLowerCase(Locale.ROOT)).filter(s -> !s.isEmpty())
                .map(s -> s.startsWith(".") ? s : "." + s).toList();
        Config cfg = new Config(env, secret,
                Integer.parseInt(env("ACCESS_TOKEN_EXPIRE_MINUTES", "30")),
                Integer.parseInt(env("PORT", "8080")),
                env("DB_URL", "jdbc:postgresql://localhost:5432/sva_db"),
                env("DB_USER", "sva_user"), env("DB_PASSWORD", "sva_password"),
                Integer.parseInt(env("DB_POOL_SIZE", "10")),
                Path.of(env("UPLOAD_DIR", "./uploads")),
                Integer.parseInt(env("MAX_UPLOAD_SIZE_MB", "5")), ext,
                Rate.parse(env("RATE_LIMIT_LOGIN", "5/minute")), Rate.parse(env("RATE_LIMIT_DEFAULT", "100/minute")),
                Boolean.parseBoolean(env("NOTIFICATIONS_ENABLED", "true")),
                env("NOTIFICATION_TIMEZONE", "America/Sao_Paulo"),
                new Smtp(env("SMTP_HOST", ""), Integer.parseInt(env("SMTP_PORT", "587")), env("SMTP_USER", ""),
                        env("SMTP_PASSWORD", ""), env("SMTP_FROM", "no-reply@sva-platform.local")),
                Boolean.parseBoolean(env("RUN_SEED", "false")),
                new Security(Arrays.stream(env("ADMIN_EMAILS", "").split(",")).map(s -> s.strip().toLowerCase(Locale.ROOT))
                        .filter(s -> !s.isEmpty()).collect(Collectors.toUnmodifiableSet()),
                        Rate.parse(env("RATE_LIMIT_REGISTER", "5/hour")), Rate.parse(env("RATE_LIMIT_ACCOUNT", "10/hour")),
                        Integer.parseInt(env("MAX_RESUMES_PER_USER", "10"))));
        if (cfg.production() && !cfg.smtp().enabled()) {
            throw new IllegalStateException("Defina SMTP_HOST: sem e-mail ninguém consegue confirmar a conta.");
        }
        return cfg;
    }

    /**
     * O segredo publicado no repositório nunca é usado: quem o conhece forja qualquer sessão. Sem um
     * SECRET_KEY próprio, produção não sobe; nos demais ambientes é gerado um aleatório a cada início.
     */
    static String resolveSecret(String environment, String configured) {
        if (configured.isEmpty() || DEFAULT_SECRET.equals(configured)) {
            if ("production".equals(environment)) {
                throw new IllegalStateException("Defina um SECRET_KEY forte e único (openssl rand -hex 32).");
            }
            LOG.warning("SECRET_KEY não definida: usando um segredo aleatório. As sessões caem a cada reinício.");
            byte[] random = new byte[32];
            new SecureRandom().nextBytes(random);
            return HexFormat.of().formatHex(random);
        }
        if (configured.length() < 32) {
            throw new IllegalStateException("SECRET_KEY deve ter pelo menos 32 caracteres (openssl rand -hex 32).");
        }
        return configured;
    }

    public boolean production() { return "production".equals(environment); }

    public long maxUploadBytes() { return (long) maxUploadMb * 1024 * 1024; }

    private static String env(String name, String fallback) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? fallback : v.strip();
    }
}
