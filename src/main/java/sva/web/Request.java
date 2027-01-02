package sva.web;

import sva.db.Model.User;
import sva.service.ApiException;

/** Usuário da requisição atual e as checagens de perfil. */
public final class Request {
    private final User user;

    Request(User user) {
        this.user = user;
    }

    /** Usuário autenticado ou {@code null}. */
    public User user() {
        return user;
    }

    public User requireUser() {
        if (user == null) {
            throw ApiException.unauthorized("Faça login para continuar");
        }
        return user;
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
