package sva.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import sva.Config;
import sva.db.Model.PlatformStats;
import sva.db.Model.User;
import sva.db.Store;
import sva.service.*;
import sva.view.AdminViews;
import sva.view.AuthViews;

/** Página inicial, cadastro, senha, e-mail, perfil, aprovação de recrutadores e saúde. */
@Controller
public class AccountController {
    private final Config cfg;
    private final Store store;
    private final AuthService auth;
    private final JobService jobs;
    private final AccountService accounts;
    private final Notifier notifier;
    private final AccountGuard guard;

    public AccountController(Config cfg, Store store, AuthService auth, JobService jobs, AccountService accounts,
                             Notifier notifier, AccountGuard guard) {
        this.cfg = cfg;
        this.store = store;
        this.auth = auth;
        this.jobs = jobs;
        this.accounts = accounts;
        this.notifier = notifier;
        this.guard = guard;
    }

    static String baseUrl(Config cfg) {
        return System.getenv().getOrDefault("APP_URL", "http://localhost:" + cfg.port());
    }

    /** A página inicial abre mesmo se o banco estiver fora (mostra zeros). */
    @GetMapping("/")
    ResponseEntity<String> home(Request req) {
        PlatformStats stats;
        try {
            stats = jobs.stats();
        } catch (RuntimeException e) {
            stats = new PlatformStats(0, 0, 0, 0);
        }
        return Web.html(AuthViews.home(req, stats));
    }

    @GetMapping("/health")
    ResponseEntity<String> health() {
        boolean up = store.db().ping();
        return ResponseEntity.status(up ? 200 : 503).contentType(MediaType.APPLICATION_JSON)
                .body("{\"status\":\"" + (up ? "ok" : "degraded") + "\",\"database\":\"" + (up ? "up" : "down") + "\"}");
    }

    @GetMapping("/login")
    ResponseEntity<String> login(Request req) {
        return req.user() != null ? Web.redirect("/dashboard") : Web.html(AuthViews.login(req, "", null));
    }

    @GetMapping("/register")
    ResponseEntity<String> registerForm(Request req) {
        return req.user() != null ? Web.redirect("/dashboard") : Web.html(AuthViews.register(req, Map.of(), null));
    }

    @PostMapping("/register")
    ResponseEntity<String> register(Request req, HttpServletRequest http,
                                    @RequestParam(name = "full_name", defaultValue = "") String fullName,
                                    @RequestParam(name = "email", defaultValue = "") String email,
                                    @RequestParam(name = "username", defaultValue = "") String username,
                                    @RequestParam(name = "password", defaultValue = "") String password,
                                    @RequestParam(name = "user_type", defaultValue = "") String userType) {
        try {
            User user = auth.register(email, username, fullName, password, userType);
            auth.sendVerification(user, baseUrl(cfg), notifier);
            return Web.ok(http, "/login", "Conta criada! Confirme o e-mail pelo link que enviamos.");
        } catch (ApiException e) {
            Map<String, String> values = Map.of("full_name", fullName, "email", email, "username", username,
                    "user_type", userType);
            return Web.html(e.status(), AuthViews.register(req, values, e.getMessage()));
        }
    }

    @GetMapping("/forgot-password")
    ResponseEntity<String> forgotForm(Request req) {
        return Web.html(AuthViews.forgotPassword(req));
    }

    @PostMapping("/forgot-password")
    ResponseEntity<String> forgot(HttpServletRequest http, @RequestParam(name = "email", defaultValue = "") String email) {
        auth.requestPasswordReset(email, baseUrl(cfg), notifier);
        return Web.ok(http, "/login", "Se o e-mail estiver cadastrado, você receberá o link em instantes.");
    }

    @GetMapping("/reset-password")
    ResponseEntity<String> resetForm(Request req, @RequestParam(name = "token", defaultValue = "") String token) {
        return Web.html(AuthViews.resetPassword(req, token));
    }

    @PostMapping("/reset-password")
    ResponseEntity<String> reset(HttpServletRequest http, @RequestParam(name = "token", defaultValue = "") String token,
                                 @RequestParam(name = "password", defaultValue = "") String password) {
        auth.resetPassword(token, password);
        return Web.ok(http, "/login", "Senha alterada. Entre com a nova senha.");
    }

    @GetMapping("/verify-email")
    ResponseEntity<String> verifyForm(Request req, @RequestParam(name = "token", defaultValue = "") String token) {
        return Web.html(AuthViews.verifyEmail(req, token));
    }

    @PostMapping("/verify-email")
    ResponseEntity<String> verify(HttpServletRequest http, @RequestParam(name = "token", defaultValue = "") String token) {
        auth.verifyEmail(token);
        return Web.ok(http, "/login", "E-mail confirmado. Você já pode entrar.");
    }

    @GetMapping("/profile")
    ResponseEntity<String> profile(Request req) {
        User user = req.requireUser();
        return Web.html(AuthViews.profile(req, user, isAdmin(user)));
    }

    @PostMapping("/profile/delete")
    ResponseEntity<String> delete(Request req, HttpServletRequest http, HttpServletResponse response,
                                  @RequestParam(name = "password", defaultValue = "") String password) {
        User user = req.requireUser();
        long wait = guard.attempt(user.username());
        if (wait > 0) {
            return Web.error(http, "/profile", "Muitas tentativas. Tente novamente em " + wait + "s.");
        }
        try {
            accounts.delete(user, password);
        } catch (ApiException e) {
            return Web.error(http, "/profile", e.getMessage());
        }
        new SecurityContextLogoutHandler().logout(http, response, SecurityContextHolder.getContext().getAuthentication());
        return Web.ok(http, "/", user.isRecruiter() ? "Sua conta foi encerrada e seus dados pessoais removidos."
                : "Sua conta e seus dados foram excluídos.");
    }

    @GetMapping("/admin/recruiters")
    ResponseEntity<String> pending(Request req) {
        requireAdmin(req);
        return Web.html(AdminViews.recruiters(req, store.pendingRecruiters()));
    }

    @PostMapping("/admin/recruiters/{id}/approve")
    ResponseEntity<String> approve(Request req, HttpServletRequest http, @PathVariable("id") String id) {
        requireAdmin(req);
        boolean done = store.approveRecruiter(Request.id(id));
        return Web.ok(http, "/admin/recruiters", done ? "Recrutador aprovado" : "Nada a aprovar");
    }

    @PostMapping("/admin/recruiters/{id}/reject")
    ResponseEntity<String> reject(Request req, HttpServletRequest http, @PathVariable("id") String id) {
        requireAdmin(req);
        boolean done = store.rejectRecruiter(Request.id(id));
        return Web.ok(http, "/admin/recruiters", done ? "Cadastro recusado" : "Nada a recusar");
    }

    private boolean isAdmin(User user) {
        return user.emailVerified() && cfg.security().adminEmails().contains(user.email());
    }

    private void requireAdmin(Request req) {
        if (!isAdmin(req.requireUser())) {
            throw ApiException.notFound("Página não encontrada");
        }
    }
}
