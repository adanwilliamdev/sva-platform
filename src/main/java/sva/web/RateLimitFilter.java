package sva.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import sva.Config;

/** Roda antes da segurança: rate limit por IP e tamanho máximo do corpo. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RateLimitFilter extends OncePerRequestFilter {
    private final RateLimiter limiter = new RateLimiter();
    private final Config cfg;

    public RateLimitFilter(Config cfg) {
        this.cfg = cfg;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return !path.startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getServletPath();
        String ip = request.getRemoteAddr();
        boolean post = "POST".equals(request.getMethod());
        long wait = limiter.check("default", ip, cfg.defaultLimit());
        if (wait == 0 && post && (path.equals("/api/login") || path.endsWith("-password"))) {
            wait = limiter.check("login", ip, cfg.loginLimit());
        }
        if (wait == 0 && post && path.equals("/api/register")) {
            wait = limiter.check("register", ip, cfg.security().registerLimit());
        }
        if (wait > 0) {
            response.setHeader("Retry-After", String.valueOf(wait));
            Web.writeJson(response, 429, "Muitas requisições. Tente novamente em " + wait + "s.");
            return;
        }
        if (request.getContentLengthLong() > cfg.maxUploadBytes() + 1024 * 1024) {
            Web.writeJson(response, 413, "Arquivo muito grande. Limite de " + cfg.maxUploadMb() + "MB.");
            return;
        }
        chain.doFilter(request, response);
    }
}
