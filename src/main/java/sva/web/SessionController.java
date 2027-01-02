package sva.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import sva.db.Model.User;

/** Estado da sessão para o Angular. Login e logout usam /login e /logout do Spring Security. */
@RestController
public class SessionController {
    record CurrentUser(int id, String username, String fullName, String type, boolean approved) {}

    /** {@code user} é nulo para visitantes. O token muda no login e no logout. */
    record Session(CurrentUser user, String csrfHeader, String csrfToken) {}

    @GetMapping(value = "/api/session", produces = MediaType.APPLICATION_JSON_VALUE)
    Session session(HttpServletRequest http) {
        User user = (User) http.getAttribute(Web.USER_ATTRIBUTE);
        CsrfToken csrf = (CsrfToken) http.getAttribute(CsrfToken.class.getName());
        CurrentUser current = user == null ? null : new CurrentUser(user.id(), user.username(), user.fullName(),
                user.userType(), user.approved());
        return new Session(current, csrf.getHeaderName(), csrf.getToken());
    }
}
