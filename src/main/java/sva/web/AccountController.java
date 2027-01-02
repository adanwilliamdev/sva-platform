package sva.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import sva.Config;
import sva.db.Model.PlatformStats;
import sva.db.Model.User;
import sva.db.Store;
import sva.service.AccountService;
import sva.service.ApiException;
import sva.service.AuthService;
import sva.service.JobService;
import sva.service.Notifier;
import sva.web.Dtos.Msg;

/** Números públicos, cadastro, senha, e-mail, conta, aprovação de recrutadores e saúde. */
@RestController
public class AccountController {
    record Register(String fullName, String email, String username, String password, String userType) {}
    record Email(String email) {}
    record Reset(String token, String password) {}
    record Token(String token) {}
    record Password(String password) {}
    record Pending(int id, String fullName, String email, String username) {}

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

    @GetMapping("/health")
    ResponseEntity<String> health() {
        boolean up = store.db().ping();
        return ResponseEntity.status(up ? 200 : 503).contentType(MediaType.APPLICATION_JSON)
                .body("{\"status\":\"" + (up ? "ok" : "degraded") + "\",\"database\":\"" + (up ? "up" : "down") + "\"}");
    }

    /** A página inicial abre mesmo se o banco estiver fora (mostra zeros). */
    @GetMapping("/api/stats")
    PlatformStats stats() {
        try {
            return jobs.stats();
        } catch (RuntimeException e) {
            return new PlatformStats(0, 0, 0, 0);
        }
    }

    @PostMapping("/api/register")
    Msg register(@RequestBody Register r) {
        User user = auth.register(Dtos.text(r.email()), Dtos.text(r.username()), Dtos.text(r.fullName()),
                Dtos.text(r.password()), Dtos.text(r.userType()));
        auth.sendVerification(user, baseUrl(cfg), notifier);
        return new Msg("Conta criada! Confirme o e-mail pelo link que enviamos.");
    }

    @PostMapping("/api/forgot-password")
    Msg forgot(@RequestBody Email body) {
        auth.requestPasswordReset(Dtos.text(body.email()), baseUrl(cfg), notifier);
        return new Msg("Se o e-mail estiver cadastrado, você receberá o link em instantes.");
    }

    @PostMapping("/api/reset-password")
    Msg reset(@RequestBody Reset body) {
        auth.resetPassword(Dtos.text(body.token()), Dtos.text(body.password()));
        return new Msg("Senha alterada. Entre com a nova senha.");
    }

    @PostMapping("/api/verify-email")
    Msg verify(@RequestBody Token body) {
        auth.verifyEmail(Dtos.text(body.token()));
        return new Msg("E-mail confirmado. Você já pode entrar.");
    }

    @PostMapping("/api/account/delete")
    Msg delete(Request req, HttpServletRequest http, HttpServletResponse response, @RequestBody Password body) {
        User user = req.requireUser();
        long wait = guard.attempt(user.username());
        if (wait > 0) {
            throw new ApiException(429, "Muitas tentativas. Tente novamente em " + wait + "s.");
        }
        accounts.delete(user, Dtos.text(body.password()));
        new SecurityContextLogoutHandler().logout(http, response, SecurityContextHolder.getContext().getAuthentication());
        return new Msg(user.isRecruiter() ? "Sua conta foi encerrada e seus dados pessoais removidos."
                : "Sua conta e seus dados foram excluídos.");
    }

    @GetMapping("/api/admin/recruiters")
    List<Pending> pending(Request req) {
        requireAdmin(req);
        return store.pendingRecruiters().stream()
                .map(u -> new Pending(u.id(), u.fullName(), u.email(), u.username())).toList();
    }

    @PostMapping("/api/admin/recruiters/{id}/approve")
    Msg approve(Request req, @PathVariable("id") String id) {
        requireAdmin(req);
        return new Msg(store.approveRecruiter(Request.id(id)) ? "Recrutador aprovado" : "Nada a aprovar");
    }

    @PostMapping("/api/admin/recruiters/{id}/reject")
    Msg reject(Request req, @PathVariable("id") String id) {
        requireAdmin(req);
        return new Msg(store.rejectRecruiter(Request.id(id)) ? "Cadastro recusado" : "Nada a recusar");
    }

    private void requireAdmin(Request req) {
        if (!SessionController.isAdmin(cfg, req.requireUser())) {
            throw ApiException.notFound("Página não encontrada");
        }
    }
}
