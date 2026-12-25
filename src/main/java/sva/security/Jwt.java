package sva.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import sva.matcher.MiniJson;

/** JWT HS256 mínimo (JDK puro): emite e valida tokens {sub, iat, exp}. */
public final class Jwt {
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();
    private static final String HEADER = B64.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

    private final byte[] key;
    private final int expireMinutes;

    public Jwt(String secret, int expireMinutes) {
        this.key = secret.getBytes(StandardCharsets.UTF_8);
        this.expireMinutes = expireMinutes;
    }

    public int expireSeconds() { return expireMinutes * 60; }

    /** Conteúdo verificado de um token. */
    public record Claims(String subject, int version, long issuedAt, long expiresAt) {}

    /** Metade da validade já passou: vale renovar o token (sessão deslizante). */
    public boolean stale(Claims c) {
        return Instant.now().getEpochSecond() - c.issuedAt() > expireSeconds() / 2;
    }

    public String create(String subject) {
        return create(subject, 0);
    }

    /** {@code version} é a versão de sessão do usuário; o logout a incrementa e invalida o token. */
    public String create(String subject, int version) {
        return createAt(subject, version, Instant.now().getEpochSecond());
    }

    String createAt(String subject, long now) {
        return createAt(subject, 0, now);
    }

    private String createAt(String subject, int version, long now) {
        String payload = "{\"sub\":\"" + escape(subject) + "\",\"ver\":" + version + ",\"iat\":" + now + ",\"exp\":" + (now + expireSeconds()) + "}";
        String body = HEADER + "." + B64.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return body + "." + B64.encodeToString(sign(body));
    }

    public Optional<String> verify(String token) {
        return claims(token).map(Claims::subject);
    }

    /** Devolve os claims se a assinatura e a validade estiverem corretas. */
    public Optional<Claims> claims(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3 || !HEADER.equals(parts[0])) {
                return Optional.empty();
            }
            byte[] expected = sign(parts[0] + "." + parts[1]);
            if (!MessageDigest.isEqual(expected, B64D.decode(parts[2]))) {
                return Optional.empty();
            }
            Object parsed = MiniJson.parse(new String(B64D.decode(parts[1]), StandardCharsets.UTF_8)).orElse(null);
            if (!(parsed instanceof Map<?, ?> claims) || !(claims.get("sub") instanceof String sub)
                    || !(claims.get("exp") instanceof Number exp) || exp.longValue() <= Instant.now().getEpochSecond()) {
                return Optional.empty();
            }
            long iat = claims.get("iat") instanceof Number n ? n.longValue() : 0;
            int version = claims.get("ver") instanceof Number v ? v.intValue() : 0;
            return Optional.of(new Claims(sub, version, iat, exp.longValue()));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private byte[] sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String escape(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}
