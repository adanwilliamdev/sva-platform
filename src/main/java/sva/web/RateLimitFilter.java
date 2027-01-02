package sva.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import sva.Config;
import sva.view.Layout;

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
        return path.startsWith("/static/") || path.startsWith("/app/") || path.equals("/favicon.ico");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getServletPath();
        String ip = request.getRemoteAddr();
        boolean post = "POST".equals(request.getMethod());
        long wait = limiter.check("default", ip, cfg.defaultLimit());
        if (wait == 0 && post && (path.equals("/login") || path.endsWith("-password"))) {
            wait = limiter.check("login", ip, cfg.loginLimit());
        }
        if (wait == 0 && post && path.equals("/register")) {
            wait = limiter.check("register", ip, cfg.security().registerLimit());
        }
        if (wait > 0) {
            response.setHeader("Retry-After", String.valueOf(wait));
            write(request, response, 429, "Muitas requisições. Tente novamente em " + wait + "s.");
            return;
        }
        if (request.getContentLengthLong() > cfg.maxUploadBytes() + 1024 * 1024) {
            write(request, response, 413, "Arquivo muito grande. Limite de " + cfg.maxUploadMb() + "MB.");
            return;
        }
        chain.doFilter(request, response);
    }

    private static void write(HttpServletRequest request, HttpServletResponse response, int status, String message)
            throws IOException {
        if (Web.wantsJson(request)) {
            Web.writeJson(response, status, message);
            return;
        }
        response.setStatus(status);
        response.setContentType("text/html;charset=UTF-8");
        response.getOutputStream().write(Layout.error(null, status, message).getBytes(StandardCharsets.UTF_8));
    }
}
