package sva.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import sva.db.Model.User;
import sva.db.Store;

/**
 * Recarrega o usuário a cada requisição e derruba a sessão se a conta foi desativada ou a versão de sessão
 * mudou (logout ou troca de senha em outro dispositivo). Não é um bean: entra só na cadeia de segurança.
 */
final class SessionUserFilter extends OncePerRequestFilter {
    private final Store store;

    SessionUserFilter(Store store) {
        this.store = store;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.startsWith("/static/") || path.startsWith("/app/") || path.equals("/favicon.ico") || path.equals("/health");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof SessionPrincipal principal) {
            User user = store.userById(principal.id())
                    .filter(u -> u.active() && u.sessionVersion() == principal.version()).orElse(null);
            if (user != null) {
                request.setAttribute(Web.USER_ATTRIBUTE, user);
            } else {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
            }
        }
        chain.doFilter(request, response);
    }
}
