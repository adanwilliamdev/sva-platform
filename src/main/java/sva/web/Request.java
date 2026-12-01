package sva.web;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import sva.db.Model.User;
import sva.service.ApiException;

/** Requisição já interpretada: query, formulário (urlencoded/multipart), cookies e usuário autenticado. */
public final class Request {

    public record FilePart(String field, String fileName, String contentType, byte[] content) {}

    public final String method;
    public final String path;
    public final String ip;
    public final Map<String, String> query = new HashMap<>();
    public final Map<String, List<String>> form = new HashMap<>();
    public final List<FilePart> files = new ArrayList<>();
    public final Map<String, String> cookies = new HashMap<>();
    public final Map<String, String> headers = new HashMap<>();
    public final Map<String, String> pathParams = new HashMap<>();
    private final Supplier<User> userSupplier;
    private User user;
    private boolean userLoaded;
    /** Mensagem flash recebida (tipo|texto), já decodificada. */
    public String flash;
    /** Token CSRF desta sessão de navegador (cookie sva_csrf, repetido como campo _csrf nos formulários). */
    public String csrf;
    /** Verdadeiro se o token acabou de ser gerado nesta requisição (ainda não está no cookie do navegador). */
    public boolean csrfIsNew;
    /** Conta mensagens não lidas do usuário (para o menu). */
    public java.util.function.ToLongFunction<User> unreadFn = u -> 0;

    public Request(String method, String path, String ip, Supplier<User> userSupplier) {
        this.method = method;
        this.path = path;
        this.ip = ip;
        this.userSupplier = userSupplier;
    }

    /** Usuário autenticado ou {@code null}. */
    public User user() {
        if (!userLoaded) {
            user = userSupplier.get();
            userLoaded = true;
        }
        return user;
    }

    /** Usuário só se já foi resolvido nesta requisição (não consulta o banco). */
    public User userIfLoaded() { return userLoaded ? user : null; }

    public long unread() {
        User u = user();
        if (u == null) {
            return 0;
        }
        try {
            return unreadFn.applyAsLong(u);
        } catch (RuntimeException e) {
            return 0; // o menu nunca deve derrubar a página
        }
    }

    public User requireUser() {
        User u = user();
        if (u == null) {
            throw ApiException.unauthorized("Faça login para continuar");
        }
        return u;
    }

    public User requireRecruiter() {
        User u = requireUser();
        if (!u.isRecruiter()) {
            throw ApiException.forbidden("Acesso restrito a recrutadores");
        }
        return u;
    }

    public User requireCandidate() {
        User u = requireUser();
        if (!u.isCandidate()) {
            throw ApiException.forbidden("Acesso restrito a candidatos");
        }
        return u;
    }

    /** Campo do formulário (ou, se ausente, da query string). */
    public String param(String name) {
        List<String> v = form.get(name);
        if (v != null && !v.isEmpty()) {
            return v.get(0);
        }
        return query.get(name);
    }

    public String param(String name, String fallback) {
        String v = param(name);
        return v == null ? fallback : v;
    }

    public Integer intParam(String name) {
        return parseInt(param(name));
    }

    public int pathInt(String name) {
        Integer v = parseInt(pathParams.get(name));
        if (v == null) {
            throw ApiException.notFound("Página não encontrada");
        }
        return v;
    }

    public FilePart file(String field) {
        return files.stream().filter(f -> f.field().equals(field)).findFirst().orElse(null);
    }

    public boolean isPost() { return "POST".equals(method); }

    static Integer parseInt(String s) {
        if (s == null) {
            return null;
        }
        try {
            long v = Long.parseLong(s.strip());
            return v >= 1 && v <= Integer.MAX_VALUE ? (int) v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
