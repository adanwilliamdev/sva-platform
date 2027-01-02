package sva.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import sva.db.Model.User;

/** Ponte entre o Servlet e as views: requisição, respostas HTML, redirecionamentos e mensagens flash. */
final class Web {
    static final String USER_ATTRIBUTE = "sva.user";
    private static final String FLASH_ATTRIBUTE = "sva.flash";

    private Web() {}

    /** O frontend Angular pede JSON; as páginas do servidor, HTML. */
    static boolean wantsJson(HttpServletRequest http) {
        String accept = http.getHeader("Accept");
        return accept != null && accept.contains("application/json");
    }

    static void writeJson(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        String escaped = message.replace("\\", "\\\\").replace("\"", "\\\"");
        response.getOutputStream().write(("{\"message\":\"" + escaped + "\"}").getBytes(StandardCharsets.UTF_8));
    }

    static Request request(HttpServletRequest http) {
        User user = (User) http.getAttribute(USER_ATTRIBUTE);
        Request req = new Request(http.getMethod(), http.getServletPath(), http.getRemoteAddr(), () -> user);
        if (http.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken token) {
            req.csrf = token.getToken();
        }
        HttpSession session = http.getSession(false);
        if (session != null && "GET".equals(http.getMethod())) { // exibida na próxima página, uma vez
            req.flash = (String) session.getAttribute(FLASH_ATTRIBUTE);
            session.removeAttribute(FLASH_ATTRIBUTE);
        }
        return req;
    }

    static void flash(HttpServletRequest http, String type, String message) {
        http.getSession().setAttribute(FLASH_ATTRIBUTE, type + "|" + message);
    }

    static ResponseEntity<String> html(String body) {
        return html(200, body);
    }

    static ResponseEntity<String> html(int status, String body) {
        return ResponseEntity.status(status)
                .contentType(new MediaType("text", "html", StandardCharsets.UTF_8)).body(body);
    }

    static ResponseEntity<String> redirect(String location) {
        return ResponseEntity.status(HttpStatus.SEE_OTHER).header(HttpHeaders.LOCATION, location).build();
    }

    static ResponseEntity<String> ok(HttpServletRequest http, String location, String message) {
        flash(http, "ok", message);
        return redirect(location);
    }

    static ResponseEntity<String> error(HttpServletRequest http, String location, String message) {
        flash(http, "error", message);
        return redirect(location);
    }

    /** Página de origem (mesmo host) ou o padrão. */
    static String back(HttpServletRequest http, String fallback) {
        String ref = http.getHeader("Referer");
        String host = http.getHeader("Host");
        if (ref != null && host != null) {
            try {
                URI u = URI.create(ref);
                if (host.equalsIgnoreCase(u.getAuthority())) {
                    return u.getRawPath() + (u.getRawQuery() != null ? "?" + u.getRawQuery() : "");
                }
            } catch (IllegalArgumentException ignored) {
                // usa o padrão
            }
        }
        return fallback;
    }
}
