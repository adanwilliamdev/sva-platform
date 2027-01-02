package sva.web;

import java.util.function.Supplier;
import sva.db.Model.User;
import sva.service.ApiException;

/** O que as views e os controllers precisam saber da requisição atual. */
public final class Request {
    public final String method;
    public final String path;
    public final String ip;
    private final Supplier<User> userSupplier;
    private User user;
    private boolean userLoaded;
    /** Mensagem de uma só exibição (tipo|texto). */
    public String flash;
    /** Token CSRF emitido pelo Spring Security (campo _csrf dos formulários). */
    public String csrf;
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

    /** Inteiro positivo ou {@code null}. */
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

    /** Identificador vindo do caminho; inválido é 404. */
    static int id(String s) {
        Integer v = parseInt(s);
        if (v == null) {
            throw ApiException.notFound("Página não encontrada");
        }
        return v;
    }
}
