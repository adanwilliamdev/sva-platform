package sva.web;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import sva.Config;
import sva.db.Model.*;
import sva.db.Store;
import sva.service.*;
import sva.view.AdminViews;
import sva.view.Format;
import sva.view.Layout;
import sva.view.ApplicationViews;
import sva.view.AuthViews;
import sva.view.ChatViews;
import sva.view.DashboardViews;
import sva.view.JobViews;
import sva.view.ResumeViews;

/** Rotas da aplicação: liga requisições HTTP aos serviços e às views. */
public final class App {
    private final Config cfg;
    private final Store store;
    private final AuthService auth;
    private final JobService jobs;
    private final ResumeService resumes;
    private final ApplicationService applications;
    private final InterviewService interviews;
    private final ChatService chat;
    private final AnalyticsService analytics;
    private final MatchService match;
    private final AccountService account;
    private final Notifier notifier;

    public App(Config cfg, Store store, AuthService auth, JobService jobs, ResumeService resumes,
               ApplicationService applications, InterviewService interviews, ChatService chat,
               AnalyticsService analytics, MatchService match, AccountService account, Notifier notifier) {
        this.account = account;
        this.notifier = notifier;
        this.cfg = cfg;
        this.store = store;
        this.auth = auth;
        this.jobs = jobs;
        this.resumes = resumes;
        this.applications = applications;
        this.interviews = interviews;
        this.chat = chat;
        this.analytics = analytics;
        this.match = match;
    }

    /** Tentativas de senha por conta, independentemente do IP. */
    private final RateLimiter accounts = new RateLimiter();

    private static String accountKey(String username) {
        String key = username.strip().toLowerCase(java.util.Locale.ROOT);
        return key.substring(0, Math.min(key.length(), 64));
    }

    private void checkAccountLimit(String username) {
        long wait = accounts.check("account", accountKey(username), cfg.security().accountLimit());
        if (wait > 0) {
            throw new ApiException(429, "Muitas tentativas nesta conta. Tente novamente em " + wait + "s.");
        }
    }

    private String baseUrl() {
        return System.getenv().getOrDefault("APP_URL", "http://localhost:" + cfg.port());
    }

    private boolean isAdmin(User user) {
        return user.emailVerified() && cfg.security().adminEmails().contains(user.email());
    }

    private User requireAdmin(Request req) {
        User user = req.requireUser();
        if (!isAdmin(user)) {
            throw ApiException.notFound("Página não encontrada");
        }
        return user;
    }

    public Router routes() {
        Router r = new Router();
        r.get("/", req -> Response.html(AuthViews.home(req, safeStats())));
        r.get("/health", this::health);

        r.get("/login", req -> req.user() != null ? Response.redirect("/dashboard") : Response.html(AuthViews.login(req, "", null)));
        r.post("/login", this::login);
        r.get("/register", req -> req.user() != null ? Response.redirect("/dashboard")
                : Response.html(AuthViews.register(req, Map.of(), null)));
        r.post("/register", this::register);
        r.post("/logout", req -> {
            if (req.user() != null) {
                auth.logout(req.user());
            }
            return Response.redirect("/").clearCookie(Server.TOKEN_COOKIE);
        });

        r.get("/forgot-password", req -> Response.html(AuthViews.forgotPassword(req)));
        r.post("/forgot-password", req -> {
            auth.requestPasswordReset(req.param("email", ""), baseUrl(), notifier);
            return Flash.ok("/login", "Se o e-mail estiver cadastrado, você receberá o link em instantes.");
        });
        r.get("/reset-password", req -> Response.html(AuthViews.resetPassword(req, req.query.getOrDefault("token", ""))));
        r.post("/reset-password", req -> {
            auth.resetPassword(req.param("token", ""), req.param("password", ""));
            return Flash.ok("/login", "Senha alterada. Entre com a nova senha.");
        });

        r.get("/verify-email", req -> Response.html(AuthViews.verifyEmail(req, req.query.getOrDefault("token", ""))));
        r.post("/verify-email", req -> {
            auth.verifyEmail(req.param("token", ""));
            return Flash.ok("/login", "E-mail confirmado. Você já pode entrar.");
        });

        r.get("/admin/recruiters", req -> {
            requireAdmin(req);
            return Response.html(AdminViews.recruiters(req, store.pendingRecruiters()));
        });
        r.post("/admin/recruiters/{id}/approve", req -> {
            requireAdmin(req);
            boolean done = store.approveRecruiter(req.pathInt("id"));
            return Flash.ok("/admin/recruiters", done ? "Recrutador aprovado" : "Nada a aprovar");
        });
        r.post("/admin/recruiters/{id}/reject", req -> {
            requireAdmin(req);
            boolean done = store.rejectRecruiter(req.pathInt("id"));
            return Flash.ok("/admin/recruiters", done ? "Cadastro recusado" : "Nada a recusar");
        });

        r.get("/resumes/{id}/file", req -> {
            Resume resume = resumes.get(req.pathInt("id"), req.requireUser());
            var file = resume.fileUrl() == null ? null : java.nio.file.Path.of(resume.fileUrl());
            if (file == null || !java.nio.file.Files.isRegularFile(file)) {
                throw ApiException.notFound("Arquivo não encontrado");
            }
            String name = java.net.URLEncoder.encode(resume.fileName(), java.nio.charset.StandardCharsets.UTF_8)
                    .replace("+", "%20");
            return Response.bytes("application/octet-stream", java.nio.file.Files.readAllBytes(file))
                    .header("Content-Disposition", "attachment; filename*=UTF-8''" + name);
        });

        r.get("/profile", req -> {
            User user = req.requireUser();
            return Response.html(AuthViews.profile(req, user, isAdmin(user)));
        });
        r.post("/profile/delete", req -> {
            User user = req.requireUser();
            checkAccountLimit(user.username());
            try {
                account.delete(user, req.param("password", ""));
            } catch (ApiException e) {
                return Flash.error("/profile", e.getMessage());
            }
            return Flash.ok("/", user.isRecruiter() ? "Sua conta foi encerrada e seus dados pessoais removidos."
                    : "Sua conta e seus dados foram excluídos.").clearCookie(Server.TOKEN_COOKIE);
        });

        r.get("/jobs", this::jobsPage);
        r.get("/jobs/{id}", this::jobDetail);
        r.post("/jobs/{id}/apply", this::apply);
        r.post("/jobs/{id}/close", req -> toggleJob(req, false));
        r.post("/jobs/{id}/reopen", req -> toggleJob(req, true));
        r.get("/post-job", req -> {
            JobService.requireApproved(req.requireRecruiter());
            return Response.html(JobViews.postJob(req, Map.of(), null));
        });
        r.post("/post-job", this::postJob);
        r.get("/jobs/{id}/edit", req -> {
            User user = req.requireRecruiter();
            Job job = jobs.get(req.pathInt("id"));
            if (job.recruiterId() != user.id()) {
                throw ApiException.forbidden("Você não tem permissão para esta ação");
            }
            return Response.html(JobViews.editJob(req, job, JobViews.jobValues(job), null));
        });
        r.post("/jobs/{id}/edit", this::editJob);

        r.get("/dashboard", this::dashboard);

        r.get("/resume", req -> Response.html(ResumeViews.resumes(req, resumes.listMine(req.requireCandidate()), Map.of(), null)));
        r.post("/resume", this::createResume);
        r.post("/resume/{id}/delete", req -> {
            resumes.delete(req.pathInt("id"), req.requireCandidate());
            return Flash.ok("/resume", "Currículo excluído");
        });
        r.get("/resumes/{id}", req -> {
            User user = req.requireUser();
            Resume resume = resumes.get(req.pathInt("id"), user);
            String owner = store.userById(resume.userId()).map(User::fullName).orElse(null);
            return Response.html(ResumeViews.resumeDetail(req, resume, owner));
        });

        r.get("/applications", this::applicationsPage);
        r.post("/applications/{id}/status", req -> {
            String message = applications.updateStatus(req.pathInt("id"), req.param("status", ""), req.requireRecruiter());
            return Flash.ok(back(req, "/applications"), message);
        });

        r.post("/applications/{id}/withdraw", req -> {
            applications.withdraw(req.pathInt("id"), req.requireCandidate());
            return Flash.ok(back(req, "/applications"), "Candidatura retirada");
        });

        r.post("/interviews", this::scheduleInterview);
        r.post("/interviews/{id}/complete", req -> {
            interviews.complete(req.pathInt("id"), req.requireRecruiter());
            return Flash.ok(back(req, "/dashboard"), "Entrevista marcada como realizada");
        });
        r.post("/interviews/{id}/cancel", req -> {
            interviews.cancel(req.pathInt("id"), req.requireRecruiter());
            return Flash.ok(back(req, "/dashboard"), "Entrevista cancelada");
        });

        r.get("/chat", req -> {
            User user = req.requireUser();
            return Response.html(ChatViews.chat(req, chat.list(user), null));
        });
        r.get("/chat/{id}", this::chatPage);
        r.get("/chat/{id}/messages", req -> {
            User user = req.requireUser();
            Integer before = req.intParam("before");
            var slice = chat.open(req.pathInt("id"), user, before);
            return Response.html(ChatViews.chatMessages(req, slice.messages(), user.id(), slice.olderThan(), before != null));
        });
        r.post("/chat/{id}/send", req -> {
            int id = req.pathInt("id");
            chat.send(id, req.requireUser(), req.param("message", ""));
            return Response.redirect("/chat/" + id);
        });
        r.post("/chat/start", req -> {
            User user = req.requireRecruiter();
            Integer jobId = req.intParam("job_id");
            if (jobId == null) {
                throw ApiException.unprocessable("Selecione uma vaga");
            }
            int id = chat.start(user, jobId, req.intParam("candidate_id"));
            return Flash.ok("/chat/" + id, "💬 Chat iniciado!");
        });
        return r;
    }

    // ------------------------------------------------------------------ handlers

    /** A página inicial continua abrindo mesmo se o banco estiver fora (mostra zeros). */
    private PlatformStats safeStats() {
        try {
            return jobs.stats();
        } catch (RuntimeException e) {
            return new PlatformStats(0, 0, 0, 0);
        }
    }

    private Response health(Request req) {
        boolean db = store.db().ping();
        return Response.json(db ? 200 : 503, "{\"status\":\"" + (db ? "ok" : "degraded")
                + "\",\"database\":\"" + (db ? "up" : "down") + "\"}");
    }

    private Response login(Request req) {
        String username = req.param("username", "");
        try {
            checkAccountLimit(username);
            String token = auth.login(username, req.param("password", ""));
            accounts.reset("account", accountKey(username));
            return Flash.ok("/dashboard", "Login realizado com sucesso! 🎉")
                    .cookie(Server.TOKEN_COOKIE, token, tokenSeconds(), cfg.production());
        } catch (AuthService.UnverifiedEmail e) {
            auth.sendVerification(e.user(), baseUrl(), notifier);
            return Response.html(e.status(), AuthViews.login(req, username, e.getMessage()));
        } catch (ApiException e) {
            return Response.html(e.status(), AuthViews.login(req, username, e.getMessage()));
        }
    }

    private Response register(Request req) {
        Map<String, String> values = new HashMap<>();
        for (String k : List.of("full_name", "email", "username", "user_type")) {
            values.put(k, req.param(k, ""));
        }
        try {
            User user = auth.register(values.get("email"), values.get("username"), values.get("full_name"),
                    req.param("password", ""), values.get("user_type"));
            auth.sendVerification(user, baseUrl(), notifier);
            return Flash.ok("/login", "Conta criada! Confirme o e-mail pelo link que enviamos.");
        } catch (ApiException e) {
            return Response.html(e.status(), AuthViews.register(req, values, e.getMessage()));
        }
    }

    private Response jobsPage(Request req) {
        User user = req.user();
        List<Resume> mine = List.of();
        Set<Integer> applied = new HashSet<>();
        if (user != null && user.isCandidate()) {
            mine = resumes.listMine(user);
            applications.mine(user).forEach(m -> applied.add(m.app().jobId()));
        }
        Integer page = req.intParam("page");
        boolean byMatch = "match".equals(req.param("sort", ""));
        Page<Job> result = jobs.search(req.param("q", ""), req.param("location", ""), page == null ? 1 : page,
                req.intParam("salary"), byMatch ? mine : List.of());
        return Response.html(JobViews.jobs(req, result, mine, applied));
    }

    private Response jobDetail(Request req) {
        User user = req.user();
        Job job = jobs.get(req.pathInt("id"));
        List<Resume> mine = List.of();
        String appliedStatus = null;
        Integer selected = null;
        sva.matcher.AiMatcher.MatchResult preview = null;
        if (user != null && user.isCandidate()) {
            mine = resumes.listMine(user);
            appliedStatus = applications.mine(user).stream().filter(m -> m.app().jobId() == job.id())
                    .map(m -> m.app().status()).findFirst().orElse(null);
            selected = req.intParam("resume_id");
            if (selected != null && appliedStatus == null) {
                preview = match.preview(user, job.id(), selected);
            }
        }
        return Response.html(JobViews.jobDetail(req, job, mine, appliedStatus, selected, preview));
    }

    private Response apply(Request req) {
        User user = req.requireCandidate();
        Integer resumeId = req.intParam("resume_id");
        if (resumeId == null) {
            throw ApiException.unprocessable("resume_id: selecione um currículo");
        }
        Application a = applications.apply(user, req.pathInt("id"), resumeId);
        return Flash.ok("/jobs", "Candidatura enviada! Compatibilidade: " + Format.pct(a.scoreOrZero()) + "%");
    }

    private Response toggleJob(Request req, boolean active) {
        String message = jobs.setActive(req.pathInt("id"), active, req.requireRecruiter());
        return Flash.ok("/applications?jobId=" + req.pathInt("id"), message);
    }

    private Response postJob(Request req) {
        User user = req.requireRecruiter();
        Map<String, String> values = new HashMap<>();
        for (String k : List.of("title", "company", "location", "salary_range", "description", "requirements", "skills_required")) {
            values.put(k, req.param(k, ""));
        }
        try {
            jobs.create(user, values.get("title"), values.get("company"), values.get("description"),
                    Lists.linesToJson(values.get("requirements")), Lists.csvToJson(values.get("skills_required")),
                    values.get("location"), values.get("salary_range"));
            return Flash.ok("/dashboard", "Vaga publicada com sucesso! 🎉");
        } catch (ApiException e) {
            return Response.html(e.status(), JobViews.postJob(req, values, e.getMessage()));
        }
    }

    private Response editJob(Request req) {
        User user = req.requireRecruiter();
        int id = req.pathInt("id");
        Map<String, String> values = new HashMap<>();
        for (String k : List.of("title", "company", "location", "salary_range", "description", "requirements", "skills_required")) {
            values.put(k, req.param(k, ""));
        }
        try {
            jobs.update(id, user, values.get("title"), values.get("company"), values.get("description"),
                    Lists.linesToJson(values.get("requirements")), Lists.csvToJson(values.get("skills_required")),
                    values.get("location"), values.get("salary_range"));
            return Flash.ok("/jobs/" + id, "Vaga atualizada com sucesso!");
        } catch (ApiException e) {
            if (e.status() == 422) {
                return Response.html(e.status(), JobViews.editJob(req, jobs.get(id), values, e.getMessage()));
            }
            throw e;
        }
    }

    private Response dashboard(Request req) {
        User user = req.requireUser();
        if (user.isRecruiter()) {
            return Response.html(DashboardViews.recruiterDashboard(req, analytics.recruiter(user), interviews.mine(user)));
        }
        return Response.html(DashboardViews.candidateDashboard(req, resumes.listMine(user), applications.mine(user), interviews.mine(user)));
    }

    private Response createResume(Request req) {
        User user = req.requireCandidate();
        Map<String, String> values = new HashMap<>();
        for (String k : List.of("title", "skills", "experience", "education")) {
            values.put(k, req.param(k, ""));
        }
        Request.FilePart file = req.file("file");
        try {
            resumes.create(user, values.get("title"), Lists.csvToJson(values.get("skills")),
                    Lists.linesToJson(values.get("experience")), Lists.linesToJson(values.get("education")),
                    file == null ? null : file.fileName(), file == null ? null : file.content());
            return Flash.ok("/resume", "Currículo salvo com sucesso!");
        } catch (ApiException e) {
            return Response.html(e.status(), ResumeViews.resumes(req, resumes.listMine(user), values, e.getMessage()));
        }
    }

    private static final int APPLICATIONS_PER_PAGE = 20;

    private static <T> Page<T> paginate(List<T> all, Integer wanted) {
        int pages = Math.max(1, (all.size() + APPLICATIONS_PER_PAGE - 1) / APPLICATIONS_PER_PAGE);
        int current = Math.min(wanted == null ? 1 : wanted, pages);
        int from = (current - 1) * APPLICATIONS_PER_PAGE;
        return new Page<>(all.subList(from, Math.min(from + APPLICATIONS_PER_PAGE, all.size())), all.size(),
                current, APPLICATIONS_PER_PAGE, "", "");
    }

    private Response applicationsPage(Request req) {
        User user = req.requireUser();
        if (user.isCandidate()) {
            List<MyApplication> newestFirst = new ArrayList<>(applications.mine(user));
            java.util.Collections.reverse(newestFirst);
            Page<MyApplication> page = paginate(newestFirst, req.intParam("page"));
            Set<Integer> interviewing = interviews.mine(user).stream()
                    .filter(iv -> "scheduled".equals(iv.interview().status())).map(iv -> iv.interview().applicationId())
                    .collect(Collectors.toSet());
            return Response.html(ApplicationViews.candidateApplications(req, page.items(), interviewing, page.total(),
                    Layout.pageNav("/applications?page=", page)));
        }
        List<Job> mine = jobs.listOfRecruiter(user);
        Integer wanted = req.intParam("jobId");
        Job current = null;
        if (wanted != null) {
            current = mine.stream().filter(j -> j.id() == wanted).findFirst()
                    .orElseThrow(() -> ApiException.forbidden("Você não tem permissão para ver estas candidaturas"));
        } else if (!mine.isEmpty()) {
            current = mine.stream().filter(Job::active).findFirst().orElse(mine.get(0));
        }
        String requested = req.param("status", "");
        String statusFilter = Set.of("pending", "reviewed", "interview", "accepted", "rejected").contains(requested)
                ? requested : "";
        List<JobApplication> all = current == null ? List.of() : applications.forJob(current.id(), user);
        Map<Integer, List<InterviewView>> byApplication = interviews.mine(user).stream()
                .collect(Collectors.groupingBy(iv -> iv.interview().applicationId()));
        List<JobApplication> filtered = all.stream()
                .filter(ja -> statusFilter.isEmpty() || (statusFilter.equals("interview")
                        ? byApplication.getOrDefault(ja.app().id(), List.of()).stream().anyMatch(iv -> "scheduled".equals(iv.interview().status()))
                        : ja.app().status().equals(statusFilter)))
                .sorted(java.util.Comparator.comparingDouble((JobApplication ja) -> ja.app().scoreOrZero()).reversed())
                .toList();
        Page<JobApplication> page = paginate(filtered, req.intParam("page"));
        Map<Integer, Resume> found = store.resumesByIds(page.items().stream().map(ja -> ja.app().resumeId()).toList());
        Map<Integer, sva.matcher.AiMatcher.MatchResult> matches = new HashMap<>();
        for (JobApplication ja : page.items()) {
            Resume resume = found.get(ja.app().resumeId());
            if (resume != null) {
                matches.put(ja.app().id(), MatchService.compute(resume, current));
            }
        }
        String base = current == null ? "" : "/applications?jobId=" + current.id()
                + (statusFilter.isEmpty() ? "" : "&status=" + statusFilter) + "&page=";
        return Response.html(ApplicationViews.recruiterApplications(req, mine, current, page.items(), all, statusFilter,
                byApplication, matches, cfg.notificationTz(), page.total(), Layout.pageNav(base, page)));
    }

    private Response scheduleInterview(Request req) {
        User user = req.requireRecruiter();
        Integer applicationId = req.intParam("application_id");
        if (applicationId == null) {
            throw ApiException.unprocessable("Selecione uma candidatura");
        }
        interviews.schedule(user, applicationId, parseWhen(req.param("scheduled_at", "")),
                req.param("location"), req.param("notes"));
        return Flash.ok(back(req, "/applications"), "Entrevista agendada com sucesso!");
    }

    private static java.time.Instant parseWhen(String text) {
        try {
            LocalDateTime local = LocalDateTime.parse(text.strip(), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            return local.atZone(Format.zone()).toInstant();
        } catch (DateTimeParseException e) {
            throw ApiException.unprocessable("scheduled_at: data/hora inválida");
        }
    }

    private Response chatPage(Request req) {
        User user = req.requireUser();
        int id = req.pathInt("id");
        chat.participantConversation(id, user.id());
        List<ConversationView> list = chat.list(user);
        ConversationView current = list.stream().filter(c -> c.id() == id).findFirst().orElse(null);
        return Response.html(ChatViews.chat(req, list, current));
    }

    // ------------------------------------------------------------------ utilidades

    private int tokenSeconds() { return cfg.tokenMinutes() * 60; }

    /** Volta para a página de origem (mesmo host) ou para o padrão. */
    private static String back(Request req, String fallback) {
        String ref = req.headers.get("referer");
        String host = req.headers.get("host");
        if (ref != null && host != null) {
            try {
                java.net.URI u = java.net.URI.create(ref);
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
