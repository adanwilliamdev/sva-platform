package com.sva.security;

import com.sva.domain.User;
import com.sva.domain.UserType;
import com.sva.web.ApiException;

/** Verificações de papel (recrutador/candidato) com a mensagem 403 de cada endpoint. */
public final class Roles {

    private Roles() {
    }

    public static User require(User user, UserType type, String message) {
        if (user.getUserType() != type) {
            throw ApiException.forbidden(message);
        }
        return user;
    }
}
