package sva.view;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** Escape de HTML e formatação em pt-BR. */
public final class Format {
    private static volatile ZoneId zone = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    public static final DateTimeFormatter INPUT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

    private static final Map<String, String> APPLICATION_LABEL = Map.of(
            "pending", "Pendente", "reviewed", "Em análise", "accepted", "Aprovado", "rejected", "Recusado");
    private static final Map<String, String> INTERVIEW_LABEL = Map.of(
            "scheduled", "Agendada", "completed", "Realizada", "cancelled", "Cancelada");

    private Format() {}

    public static void zone(String id) { zone = ZoneId.of(id); }

    public static ZoneId zone() { return zone; }

    /** Escapa texto para uso em HTML (conteúdo e atributos). */
    public static String e(Object value) {
        if (value == null) {
            return "";
        }
        String s = value.toString();
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    public static String date(Instant t) { return t == null ? "" : DATE.format(t.atZone(zone)); }

    public static String dateTime(Instant t) { return t == null ? "" : DATE_TIME.format(t.atZone(zone)); }

    public static String time(Instant t) { return t == null ? "" : TIME.format(t.atZone(zone)); }

    public static long pct(double score) { return Math.round(score); }

    public static String score(double score) {
        long p = pct(score);
        String band = p >= 75 ? "high" : p >= 50 ? "mid" : "low";
        return "<span class=\"score " + band + "\">" + p + "%</span>";
    }

    public static String relative(Instant t) {
        long min = Math.max(0, java.time.Duration.between(t, Instant.now()).toMinutes());
        return min < 1 ? "agora" : min < 60 ? "há " + min + " min" : min < 1440 ? "há " + min / 60 + " h"
                : min < 10080 ? "há " + min / 1440 + " d" : date(t);
    }

    public static String applicationLabel(String status) { return APPLICATION_LABEL.getOrDefault(status, status); }

    public static String interviewLabel(String status) { return INTERVIEW_LABEL.getOrDefault(status, status); }

    public static String applicationBadge(String status) {
        String cls = switch (status) {
            case "accepted" -> "b-success";
            case "rejected" -> "b-danger";
            case "reviewed" -> "b-info";
            default -> "b-muted";
        };
        return "<span class=\"badge " + cls + "\">" + e(applicationLabel(status)) + "</span>";
    }

    public static String interviewBadge(String status) {
        String cls = switch (status) {
            case "completed" -> "b-success";
            case "cancelled" -> "b-danger";
            default -> "b-info";
        };
        return "<span class=\"badge " + cls + "\">" + e(interviewLabel(status)) + "</span>";
    }
}
