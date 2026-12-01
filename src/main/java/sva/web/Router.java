package sva.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Roteador por método + padrão de caminho com variáveis ({id}). */
public final class Router {

    @FunctionalInterface
    public interface Handler {
        Response handle(Request request) throws Exception;
    }

    private record Route(String method, String[] segments, Handler handler) {}

    public record Match(Handler handler, Map<String, String> params, boolean pathExists) {}

    private final List<Route> routes = new ArrayList<>();

    public Router get(String pattern, Handler h) { return add("GET", pattern, h); }

    public Router post(String pattern, Handler h) { return add("POST", pattern, h); }

    private Router add(String method, String pattern, Handler h) {
        routes.add(new Route(method, split(pattern), h));
        return this;
    }

    /** Procura a rota; {@code handler} é nulo se o caminho existe só com outro método (405) ou não existe (404). */
    public Match find(String method, String path) {
        String[] parts = split(path);
        boolean pathExists = false;
        for (Route r : routes) {
            Map<String, String> params = new java.util.HashMap<>();
            if (!matches(r.segments(), parts, params)) {
                continue;
            }
            pathExists = true;
            if (r.method().equals(method) || ("HEAD".equals(method) && "GET".equals(r.method()))) {
                return new Match(r.handler(), params, true);
            }
        }
        return new Match(null, Map.of(), pathExists);
    }

    private static boolean matches(String[] pattern, String[] parts, Map<String, String> params) {
        if (pattern.length != parts.length) {
            return false;
        }
        for (int i = 0; i < pattern.length; i++) {
            String p = pattern[i];
            if (p.startsWith("{") && p.endsWith("}")) {
                params.put(p.substring(1, p.length() - 1), parts[i]);
            } else if (!p.equals(parts[i])) {
                return false;
            }
        }
        return true;
    }

    private static String[] split(String path) {
        String trimmed = path.replaceAll("^/+|/+$", "");
        return trimmed.isEmpty() ? new String[0] : trimmed.split("/");
    }
}
