package sva.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import sva.matcher.MiniJson;

/** Listas guardadas como JSON em texto (formato herdado da API original) ou CSV livre. */
public final class Lists {
    private Lists() {}

    /** Lê um campo que pode ser lista JSON (["a","b"]) ou texto separado por vírgula. */
    public static List<String> parse(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        Object parsed = MiniJson.parse(value).orElse(null);
        if (parsed instanceof List<?> list) {
            return list.stream().map(String::valueOf).filter(s -> !s.isEmpty()).toList();
        }
        if (parsed instanceof String s) {
            return s.isEmpty() ? List.of() : List.of(s);
        }
        if (parsed != null) {
            return List.of();
        }
        return Arrays.stream(value.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    /** "Python, SQL" → ["Python","SQL"] em JSON; null se vazio. */
    public static String csvToJson(String value) {
        return toJson(split(value, ","));
    }

    /** Um item por linha → lista JSON; null se vazio. */
    public static String linesToJson(String value) {
        return toJson(split(value, "\\R"));
    }

    private static List<String> split(String value, String regex) {
        if (value == null) {
            return List.of();
        }
        return Arrays.stream(value.split(regex)).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    public static String toJson(List<String> items) {
        if (items.isEmpty()) {
            return null;
        }
        List<String> quoted = new ArrayList<>();
        for (String item : items) {
            quoted.add(quote(item));
        }
        return "[" + String.join(",", quoted) + "]";
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c < 0x20 ? String.format("\\u%04x", (int) c) : String.valueOf(c));
            }
        }
        return sb.append('"').toString();
    }

    public static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
