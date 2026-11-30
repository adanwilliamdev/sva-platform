package com.sva.security;

import com.sva.domain.User;
import com.sva.repository.UserRepository;
import com.sva.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Resolve {@code @CurrentUser User}: lê o cabeçalho {@code Authorization: Bearer <jwt>}, valida o token e
 * carrega o usuário ativo. As mensagens 401 são as mesmas da API original.
 */
@Component
public class CurrentUserResolver implements HandlerMethodArgumentResolver {

    private final JwtService jwt;
    private final UserRepository users;

    public CurrentUserResolver(JwtService jwt, UserRepository users) {
        this.jwt = jwt;
        this.users = users;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentUser.class) && User.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        String token = bearerToken(request == null ? null : request.getHeader("Authorization"));
        if (token == null) {
            throw ApiException.unauthorized("Not authenticated");
        }
        var claims = jwt.decode(token).orElseThrow(() -> ApiException.unauthorized("Invalid authentication credentials"));
        User user = users.findByUsername(claims.getSubject()).orElseThrow(() -> ApiException.unauthorized("User not found"));
        if (!user.isActive()) {
            throw ApiException.unauthorized("Inactive user");
        }
        return user;
    }

    /** Extrai o token de "Bearer xxx" (esquema case-insensitive); {@code null} se ausente/outro esquema. */
    static String bearerToken(String header) {
        if (header == null) {
            return null;
        }
        String[] parts = header.strip().split("\\s+", 2);
        if (parts.length != 2 || !"bearer".equalsIgnoreCase(parts[0]) || parts[1].isBlank()) {
            return null;
        }
        return parts[1];
    }
}
