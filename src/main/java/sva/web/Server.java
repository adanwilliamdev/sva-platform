package sva.web;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import sva.Config;
import sva.service.ApiException;
import sva.service.AuthService;
import sva.view.Layout;

/** Servidor HTTP (com.sun.net.httpserver): parsing, segurança, rate limit, rotas e tratamento de erros. */
public final class Server {
    private static final Logger LOG = Logger.getLogger(Server.class.getName());
    public static final String TOKEN_COOKIE = "sva_token";
    public static final String FLASH_COOKIE = "sva_flash";
    public static final String CSRF_COOKIE = "sva_csrf";
    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();
    private static final int MAX_FORM_BYTES = 1024 * 1024;
    private static final Pattern SAFE_STATIC = Pattern.compile("[A-Za-z0-9._-]+");

    private final Config cfg;
    private final AuthService auth;
    private final Router router;
    private final RateLimiter limiter = new RateLimiter();
    private final boolean trustProxy = Boolean.parseBoolean(System.getenv().getOrDefault("TRUST_PROXY", "false"));
    private java.util.function.ToLongFunction<sva.db.Model.User> unread = u -> 0;
    private HttpServer http;

    public Server(Config cfg, AuthService auth, Router router) {
        this.cfg = cfg;
        this.auth = auth;
        this.router = router;
    }

    /** Função usada pelo menu para contar mensagens não lidas. */
    public Server unread(java.util.function.ToLongFunction<sva.db.Model.User> fn) {
        this.unread = fn;
        return this;
    }

    public void start() throws IOException {
        http = HttpServer.create(new InetSocketAddress(cfg.port()), 0);
        http.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        http.createContext("/", this::handle);
        http.start();
        LOG.info("SVA no ar em http://localhost:" + cfg.port());
    }

    public void stop() {
        if (http != null) {
            http.stop(1);
        }
    }

    // ------------------------------------------------------------------ ciclo da requisição

    private void handle(HttpExchange ex) throws IOException {
        long started = System.nanoTime();
        Response response;
        Request req = null;
        try {
            req = parse(ex);
            response = dispatch(req, ex);
        } catch (ApiException e) {
            response = fail(req, e);
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Erro não tratado em " + ex.getRequestMethod() + " " + ex.getRequestURI().getPath(), e);
            response = Response.html(500, Layout.error(req, 500, "Erro interno do servidor."));
        }
        if (req != null && req.flash != null && response.status < 300 && !response.headers.containsKey("Set-Cookie")) {
            response.clearCookie(FLASH_COOKIE);
        }
        if (req != null && !isAsset(req.path)) {
            if (req.csrfIsNew) {
                response.cookie(CSRF_COOKIE, req.csrf, 60 * 60 * 24 * 30, cfg.production());
            }
            renewSession(req, response);
            LOG.info(req.method + " " + req.path + " " + response.status + " "
                    + (System.nanoTime() - started) / 1_000_000 + "ms " + req.ip);
        }
        send(ex, response);
    }

    private static boolean isAsset(String path) {
        return path.startsWith("/static/") || path.equals("/favicon.ico");
    }

    /** Sessão deslizante: quem continua usando o site não é deslogado no meio do uso. */
    private void renewSession(Request req, Response response) {
        String token = req.cookies.get(TOKEN_COOKIE);
        boolean touchesToken = response.headers.getOrDefault("Set-Cookie", java.util.List.of()).stream()
                .anyMatch(c -> c.startsWith(TOKEN_COOKIE + "="));
        if (token != null && !touchesToken && req.userIfLoaded() != null) {
            auth.renewal(token).ifPresent(t ->
                    response.cookie(TOKEN_COOKIE, t, cfg.tokenMinutes() * 60, cfg.production()));
        }
    }

    private static String newToken() {
        byte[] b = new byte[24];
        RANDOM.nextBytes(b);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    /** Double-submit cookie: o campo _csrf do formulário precisa ser igual ao cookie. */
    private static void checkCsrf(Request req) {
        String sent = req.param("_csrf");
        if (req.csrfIsNew || sent == null
                || !java.security.MessageDigest.isEqual(sent.getBytes(StandardCharsets.UTF_8),
                        req.csrf.getBytes(StandardCharsets.UTF_8))) {
            throw ApiException.forbidden("A sessão do formulário expirou. Recarregue a página e tente novamente.");
        }
    }

    private Response dispatch(Request req, HttpExchange ex) throws Exception {
        String path = req.path;
        if (path.startsWith("/static/") || path.equals("/favicon.ico")) {
            return staticFile(path.equals("/favicon.ico") ? "favicon.ico" : path.substring("/static/".length()));
        }
        long wait = limiter.check("default", req.ip, cfg.defaultLimit());
        if (wait == 0 && req.isPost() && (path.equals("/login") || path.endsWith("-password"))) {
            wait = limiter.check("login", req.ip, cfg.loginLimit());
        }
        if (wait == 0 && req.isPost() && path.equals("/register")) {
            wait = limiter.check("register", req.ip, cfg.security().registerLimit());
        }
        if (wait > 0) {
            return Response.html(429, Layout.error(req, 429, "Muitas requisições. Tente novamente em " + wait + "s."))
                    .header("Retry-After", String.valueOf(wait));
        }
        Router.Match match = router.find(req.method, path);
        if (match.handler() == null) {
            throw match.pathExists() ? new ApiException(405, "Método não permitido")
                    : ApiException.notFound("Página não encontrada");
        }
        if (req.isPost()) {
            checkOrigin(req);
            readBody(req, ex);
            checkCsrf(req);
        }
        req.pathParams.putAll(match.params());
        return match.handler().handle(req);
    }

    private Response fail(Request req, ApiException e) {
        if (req == null) {
            return Response.text(e.status(), e.getMessage());
        }
        if (e.status() == 401) {
            return Flash.error("/login", e.getMessage());
        }
        if (req.isPost() && e.status() != 405 && e.status() != 413) {
            return Flash.error(refererPath(req), e.getMessage());
        }
        return Response.html(e.status(), Layout.error(req, e.status(), e.getMessage()));
    }

    private static String refererPath(Request req) {
        String ref = req.headers.get("referer");
        String host = req.headers.get("host");
        if (ref != null && host != null) {
            try {
                URI u = URI.create(ref);
                if (host.equalsIgnoreCase(u.getAuthority())) {
                    return u.getRawPath() + (u.getRawQuery() != null ? "?" + u.getRawQuery() : "");
                }
            } catch (IllegalArgumentException ignored) {
                // referer inválido: volta para a home
            }
        }
        return "/";
    }

    // ------------------------------------------------------------------ parsing

    private Request parse(HttpExchange ex) {
        String ip = ex.getRemoteAddress().getAddress().getHostAddress();
        if (trustProxy) {
            String fwd = ex.getRequestHeaders().getFirst("X-Forwarded-For");
            if (fwd != null && !fwd.isBlank()) {
                // o último endereço é o acrescentado pelo nosso proxy; os anteriores vêm do cliente
                String[] hops = fwd.split(",");
                ip = hops[hops.length - 1].strip();
            }
        }
        Map<String, String> cookies = new HashMap<>();
        String cookieHeader = ex.getRequestHeaders().getFirst("Cookie");
        if (cookieHeader != null) {
            for (String pair : cookieHeader.split(";")) {
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    cookies.put(pair.substring(0, eq).strip(), decode(pair.substring(eq + 1).strip()));
                }
            }
        }
        Request req = new Request(ex.getRequestMethod().toUpperCase(), ex.getRequestURI().getPath(), ip,
                () -> auth.userFromToken(cookies.get(TOKEN_COOKIE)).orElse(null));
        req.cookies.putAll(cookies);
        String csrf = cookies.get(CSRF_COOKIE);
        req.csrfIsNew = csrf == null || csrf.length() < 20;
        req.csrf = req.csrfIsNew ? newToken() : csrf;
        req.unreadFn = unread;
        for (Map.Entry<String, java.util.List<String>> h : ex.getRequestHeaders().entrySet()) {
            if (h.getKey() != null && !h.getValue().isEmpty()) {
                req.headers.put(h.getKey().toLowerCase(), h.getValue().get(0));
            }
        }
        parseUrlEncoded(ex.getRequestURI().getRawQuery(), req.query);
        req.flash = cookies.get(FLASH_COOKIE);
        return req;
    }

    private static void parseUrlEncoded(String raw, Map<String, String> into) {
        if (raw == null || raw.isEmpty()) {
            return;
        }
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            String k = decode(eq < 0 ? pair : pair.substring(0, eq));
            String v = eq < 0 ? "" : decode(pair.substring(eq + 1));
            into.putIfAbsent(k, v);
        }
    }

    private static String decode(String s) {
        try {
            return URLDecoder.decode(s, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return s;
        }
    }

    private void readBody(Request req, HttpExchange ex) throws IOException {
        String type = req.headers.getOrDefault("content-type", "");
        boolean multipart = type.toLowerCase().startsWith("multipart/form-data");
        long limit = multipart ? cfg.maxUploadBytes() + MAX_FORM_BYTES : MAX_FORM_BYTES;
        byte[] body;
        try (InputStream in = ex.getRequestBody()) {
            body = in.readNBytes((int) limit + 1);
        }
        if (body.length > limit) {
            throw new ApiException(413, multipart ? "Arquivo muito grande. Limite de " + cfg.maxUploadMb() + "MB."
                    : "Requisição grande demais.");
        }
        if (multipart) {
            for (Multipart.Part p : Multipart.parse(type, body)) {
                if (p.fileName() != null) {
                    if (!p.fileName().isEmpty()) {
                        req.files.add(new Request.FilePart(p.name(), p.fileName(), p.contentType(), p.data()));
                    }
                } else {
                    req.form.computeIfAbsent(p.name(), k -> new java.util.ArrayList<>())
                            .add(new String(p.data(), StandardCharsets.UTF_8));
                }
            }
        } else {
            String text = new String(body, StandardCharsets.UTF_8);
            if (!text.isEmpty()) {
                for (String pair : text.split("&")) {
                    int eq = pair.indexOf('=');
                    String k = decode((eq < 0 ? pair : pair.substring(0, eq)).replace('+', ' '));
                    String v = eq < 0 ? "" : decode(pair.substring(eq + 1).replace('+', ' '));
                    req.form.computeIfAbsent(k, x -> new java.util.ArrayList<>()).add(v);
                }
            }
        }
    }

    /** Proteção CSRF extra: se o navegador informou a origem, ela precisa ser a deste host. */
    private static void checkOrigin(Request req) {
        String host = req.headers.get("host");
        String origin = req.headers.get("origin");
        if (origin == null) {
            origin = req.headers.get("referer");
        }
        if (origin == null || host == null) {
            return;
        }
        try {
            if (!host.equalsIgnoreCase(URI.create(origin).getAuthority())) {
                throw ApiException.forbidden("Origem da requisição não permitida");
            }
        } catch (IllegalArgumentException e) {
            throw ApiException.forbidden("Origem da requisição não permitida");
        }
    }

    // ------------------------------------------------------------------ estáticos e envio

    private static Response staticFile(String name) throws IOException {
        if (!SAFE_STATIC.matcher(name).matches() || name.startsWith(".")) {
            throw ApiException.notFound("Página não encontrada");
        }
        try (InputStream in = Server.class.getResourceAsStream("/static/" + name)) {
            if (in == null) {
                throw ApiException.notFound("Página não encontrada");
            }
            String type = name.endsWith(".css") ? "text/css; charset=UTF-8"
                    : name.endsWith(".js") ? "text/javascript; charset=UTF-8"
                    : name.endsWith(".woff2") ? "font/woff2"
                    : name.endsWith(".ico") ? "image/x-icon" : "application/octet-stream";
            return Response.bytes(type, in.readAllBytes()).header("Cache-Control", "public, max-age=3600");
        }
    }

    private void send(HttpExchange ex, Response r) throws IOException {
        Headers out = ex.getResponseHeaders();
        r.headers.forEach((k, v) -> v.forEach(val -> out.add(k, val)));
        out.set("X-Content-Type-Options", "nosniff");
        if (cfg.production()) { // só vale sob HTTPS; o navegador ignora em HTTP
            out.set("Strict-Transport-Security", "max-age=31536000");
        }
        out.set("X-Frame-Options", "SAMEORIGIN");
        out.set("Referrer-Policy", "same-origin");
        out.set("Content-Security-Policy",
                "default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'self'; form-action 'self'");
        if (r.status >= 200 && r.status < 400 && !r.headers.containsKey("Cache-Control")) {
            out.set("Cache-Control", "no-store");
        }
        boolean head = "HEAD".equals(ex.getRequestMethod());
        if (r.body.length == 0 || head) {
            ex.sendResponseHeaders(r.status, -1);
        } else {
            ex.sendResponseHeaders(r.status, r.body.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(r.body);
            }
        }
        ex.close();
    }
}
