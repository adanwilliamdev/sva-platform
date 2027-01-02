package sva.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import sva.Config;
import sva.db.Model.User;
import sva.service.ChatService;

/** Estado da sessão para o Angular. Login e logout usam /api/login e /api/logout do Spring Security. */
@RestController
public class SessionController {
    record CurrentUser(int id, String username, String email, String fullName, String type, boolean approved,
                       boolean admin) {}

    /** {@code user} é nulo para visitantes. O token muda no login e no logout. */
    record Session(CurrentUser user, long unread, String timeZone, String csrfHeader, String csrfToken) {}

    private final Config cfg;
    private final ChatService chat;

    public SessionController(Config cfg, ChatService chat) {
        this.cfg = cfg;
        this.chat = chat;
    }

    static boolean isAdmin(Config cfg, User user) {
        return user.emailVerified() && cfg.security().adminEmails().contains(user.email());
    }

    @GetMapping("/api/session")
    Session session(HttpServletRequest http) {
        User user = (User) http.getAttribute(Web.USER_ATTRIBUTE);
        CsrfToken csrf = (CsrfToken) http.getAttribute(CsrfToken.class.getName());
        CurrentUser current = null;
        long unread = 0;
        if (user != null) {
            current = new CurrentUser(user.id(), user.username(), user.email(), user.fullName(), user.userType(),
                    user.approved(), isAdmin(cfg, user));
            unread = chat.unread(user);
        }
        return new Session(current, unread, cfg.notificationTz(), csrf.getHeaderName(), csrf.getToken());
    }
}
