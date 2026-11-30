package com.sva.config;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Limite de requisições por janela fixa (ex.: {@code 5/minute}). */
public record RateLimit(int limit, int windowSeconds, String spec) {

    private static final Pattern FORMAT =
            Pattern.compile("^\\s*(\\d+)\\s*/\\s*(second|minute|hour|day)s?\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Map<String, Integer> UNIT_SECONDS =
            Map.of("second", 1, "minute", 60, "hour", 3600, "day", 86_400);

    /** Converte {@code "5/minute"} em {@link RateLimit}. */
    public static RateLimit parse(String spec) {
        Matcher m = spec == null ? null : FORMAT.matcher(spec);
        if (m == null || !m.matches()) {
            throw new IllegalArgumentException(
                    "Formato de rate limit inválido: \"" + spec + "\" (use ex.: 5/minute)");
        }
        String unit = m.group(2).toLowerCase(Locale.ROOT);
        return new RateLimit(Integer.parseInt(m.group(1)), UNIT_SECONDS.get(unit), m.group(1) + "/" + unit);
    }

    /** Texto usado na mensagem de erro 429 (ex.: {@code 5 per 1 minute}). */
    public String description() {
        return spec.replace("/", " per 1 ");
    }
}
