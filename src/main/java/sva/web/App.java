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
import sva.view.Format;
import sva.view.Views;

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

    public App(Config cfg, Store store, AuthService auth, JobService jobs, ResumeService resumes,
               ApplicationService applications, InterviewService interviews, ChatService chat,
               AnalyticsService analytics, MatchService match) {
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

    public Router routes() {
        Router r = new Router();
        r.get("/", req -> Response.html(Views.home(req, safeStats())));
        r.get("/health", this::health);

        r.get("/login", req -> req.user() != null ? Response.redirect("/dashboard") : Response.html(Views.login(req, "", null)));
        r.post("/login", this::login);
        r.get("/register", req -> req.user() != null ? Response.redirect("/dashboard")
                : Response.html(Views.register(req, Map.of(), null)));
        r.post("/register", this::register);
        r.post("/logout", req -> {
            if (req.user() != null) {
                auth.logout(req.user());
            }
            return Response.redirect("/").clearCookie(Server.TOKEN_COOKIE);
        });

        r.get("/forgot-password", req -> Response.html(Views.forgotPassword(req)));
        r.post("/forgot-password", req -> {
            String base = System.getenv().getOrDefault("APP_URL", "http://localhost:" + cfg.port());
            auth.requestPasswordReset(req.param("email", ""), base, new Notifier(cfg));
            return Flash.ok("/login", "Se o e-mail estiver cadastrado, você receberá o link em instantes.");
        });
        r.get("/reset-password", req -> Response.html(Views.resetPassword(req, req.query.getOrDefault("token", ""))));
        r.post("/reset-password", req -> {
            auth.resetPassword(req.param("token", ""), req.param("password", ""));
            return Flash.ok("/login", "Senha alterada. Entre com a nova senha.");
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

        r.get("/profile", req -> Response.html(Views.profile(req, req.requireUser())));
        r.post("/profile/delete", req -> {
            User user = req.requireUser();
            if (!sva.security.Passwords.matches(req.param("password", ""), user.hashedPassword())) {
                return Flash.error("/profile", "Senha incorreta. A conta não foi excluída.");
            }
            List<Resume> files = store.resumesOfUser(user.id());
            store.deleteAccount(user.id());
            var processor = new FileProcessor(cfg);
            files.stream().map(Resume::fileUrl).filter(f -> f != null && !f.isEmpty()).forEach(processor::delete);
            return Flash.ok("/", "Sua conta e seus dados foram excluídos.").clearCookie(Server.TOKEN_COOKIE);
        });

        r.get("/jobs", this::jobsPage);
        r.get("/jobs/{id}", this::jobDetail);
        r.post("/jobs/{id}/apply", this::apply);
        r.post("/jobs/{id}/close", req -> toggleJob(req, false));
        r.post("/jobs/{id}/reopen", req -> toggleJob(req, true));
        r.get("/post-job", req -> {
            req.requireRecruiter();
            return Response.html(Views.postJob(req, Map.of(), null));
        });
        r.post("/post-job", this::postJob);
        r.get("/jobs/{id}/edit", req -> {
            User user = req.requireRecruiter();
            Job job = jobs.get(req.pathInt("id"));
            if (job.recruiterId() != user.id()) {
                throw ApiException.forbidden("Você não tem permissão para esta ação");
            }
            return Response.html(Views.editJob(req, job, Views.jobValues(job), null));
        });
        r.post("/jobs/{id}/edit", this::editJob);

        r.get("/dashboard", this::dashboard);

        r.get("/resume", req -> Response.html(Views.resumes(req, resumes.listMine(req.requireCandidate()), Map.of(), null)));
        r.post("/resume", this::createResume);
        r.post("/resume/{id}/delete", req -> {
            resumes.delete(req.pathInt("id"), req.requireCandidate());
            return Flash.ok("/resume", "Currículo excluído");
        });
        r.get("/resumes/{id}", req -> {
            User user = req.requireUser();
            Resume resume = resumes.get(req.pathInt("id"), user);
            String owner = store.userById(resume.userId()).map(User::fullName).orElse(null);
            return Response.html(Views.resumeDetail(req, resume, owner));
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
            return Response.html(Views.chat(req, chat.list(user), null));
        });
        r.get("/chat/{id}", this::chatPage);
        r.get("/chat/{id}/messages", req -> {
            User user = req.requireUser();
            return Response.html(Views.chatMessages(req, chat.open(req.pathInt("id"), user), user.id()));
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
            String token = auth.login(username, req.param("password", ""));
            return Flash.ok("/dashboard", "Login realizado com sucesso! 🎉")
                    .cookie(Server.TOKEN_COOKIE, token, tokenSeconds(), cfg.production());
        } catch (ApiException e) {
            return Response.html(e.status(), Views.login(req, username, e.getMessage()));
        }
    }

    private Response register(Request req) {
        Map<String, String> values = new HashMap<>();
        for (String k : List.of("full_name", "email", "username", "user_type")) {
            values.put(k, req.param(k, ""));
        }
        try {
            auth.register(values.get("email"), values.get("username"), values.get("full_name"),
                    req.param("password", ""), values.get("user_type"));
            return Flash.ok("/login", "Conta criada com sucesso! Faça login para continuar.");
        } catch (ApiException e) {
            return Response.html(e.status(), Views.register(req, values, e.getMessage()));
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
        String q = req.param("q", "").strip(), loc = req.param("location", "").strip();
        int wanted = page == null ? 1 : page;
        Integer min = req.intParam("salary");
        boolean byMatch = "match".equals(req.param("sort", "")) && !mine.isEmpty();
        Page<Job> result;
        if (min == null && !byMatch) {
            result = jobs.search(q, loc, wanted);
        } else {
            List<Job> found = new ArrayList<>(store.searchJobs(q, loc, 500, 0));
            if (min != null) {
                found.removeIf(j -> salaryFloor(j.salaryRange()) < min);
            }
            if (byMatch) {
                Map<Integer, Double> score = new HashMap<>();
                for (Job j : found) {
                    for (Resume r : mine) {
                        score.merge(j.id(), MatchService.compute(r, j).score(), Math::max);
                    }
                }
                found.sort(java.util.Comparator.comparingDouble((Job j) -> score.get(j.id())).reversed());
            }
            int size = JobService.PAGE_SIZE;
            int current = Math.max(1, Math.min(wanted, (found.size() + size - 1) / size));
            result = new Page<>(found.subList(Math.min((current - 1) * size, found.size()), Math.min(current * size, found.size())),
                    found.size(), current, size, q, loc);
        }
        return Response.html(Views.jobs(req, result, mine, applied));
    }

    private static long salaryFloor(String text) {
        var m = java.util.regex.Pattern.compile("\\d[\\d.]*").matcher(text == null ? "" : text);
        return m.find() ? Long.parseLong(m.group().replace(".", "")) : 0;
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
        return Response.html(Views.jobDetail(req, job, mine, appliedStatus, selected, preview));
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
            return Response.html(e.status(), Views.postJob(req, values, e.getMessage()));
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
                return Response.html(e.status(), Views.editJob(req, jobs.get(id), values, e.getMessage()));
            }
            throw e;
        }
    }

    private Response dashboard(Request req) {
        User user = req.requireUser();
        if (user.isRecruiter()) {
            return Response.html(Views.recruiterDashboard(req, analytics.recruiter(user), interviews.mine(user)));
        }
        return Response.html(Views.candidateDashboard(req, resumes.listMine(user), applications.mine(user), interviews.mine(user)));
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
            return Response.html(e.status(), Views.resumes(req, resumes.listMine(user), values, e.getMessage()));
        }
    }

    private Response applicationsPage(Request req) {
        User user = req.requireUser();
        if (user.isCandidate()) {
            return Response.html(Views.candidateApplications(req, applications.mine(user), interviews.mine(user).stream()
                    .filter(iv -> "scheduled".equals(iv.interview().status())).map(iv -> iv.interview().applicationId())
                    .collect(Collectors.toSet())));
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
        String statusFilter = req.param("status", "");
        List<JobApplication> all = current == null ? List.of() : applications.forJob(current.id(), user);
        Map<Integer, List<InterviewView>> byApplication = interviews.mine(user).stream()
                .collect(Collectors.groupingBy(iv -> iv.interview().applicationId()));
        List<JobApplication> apps = all.stream()
                .filter(ja -> statusFilter.isEmpty() || (statusFilter.equals("interview")
                        ? byApplication.getOrDefault(ja.app().id(), List.of()).stream().anyMatch(iv -> "scheduled".equals(iv.interview().status()))
                        : ja.app().status().equals(statusFilter)))
                .sorted(java.util.Comparator.comparingDouble((JobApplication ja) -> ja.app().scoreOrZero()).reversed())
                .toList();
        Map<Integer, sva.matcher.AiMatcher.MatchResult> matches = new HashMap<>();
        for (JobApplication ja : apps) {
            store.resume(ja.app().resumeId()).ifPresent(r -> matches.put(ja.app().id(), MatchService.compute(r, mine.stream()
                    .filter(j -> j.id() == ja.app().jobId()).findFirst().orElseThrow())));
        }
        return Response.html(Views.recruiterApplications(req, mine, current, apps, all, statusFilter, byApplication, matches, cfg.notificationTz()));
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
        return Response.html(Views.chat(req, list, current));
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
