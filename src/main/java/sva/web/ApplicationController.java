package sva.web;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sva.Config;
import sva.db.Model.Application;
import sva.db.Model.Job;
import sva.db.Model.JobApplication;
import sva.db.Model.MyApplication;
import sva.db.Model.RecruiterAnalytics;
import sva.db.Model.Resume;
import sva.db.Model.User;
import sva.db.Store;
import sva.service.AnalyticsService;
import sva.service.ApiException;
import sva.service.ApplicationService;
import sva.service.InterviewService;
import sva.service.JobService;
import sva.service.MatchService;
import sva.service.ResumeService;
import sva.web.Dtos.InterviewDto;
import sva.web.Dtos.Match;
import sva.web.Dtos.Msg;

/** Painéis, candidaturas e entrevistas. */
@RestController
public class ApplicationController {
    private static final int PER_PAGE = 20;

    record Mine(int id, int jobId, String title, String company, String location, String status, double score,
                Instant appliedAt, boolean interviewing) {}
    record MinePage(List<Mine> items, int total, int page, int pages) {}
    record Dashboard(int resumes, List<Mine> applications, RecruiterAnalytics analytics,
                     List<InterviewDto> interviews) {}
    record JobRef(int id, String title, boolean active) {}
    record Received(int id, int jobId, int candidateId, int resumeId, String candidateName, String status,
                    double score, Instant appliedAt, Match match, List<InterviewDto> interviews) {}
    record ReceivedPage(List<JobRef> jobs, JobRef current, Map<String, Long> counts, List<Received> items,
                        int total, int page, int pages) {}
    record Status(String status) {}
    record Schedule(Integer applicationId, String scheduledAt, String location, String notes) {}
    private record Slice<T>(List<T> items, int page, int pages) {}

    private final Config cfg;
    private final Store store;
    private final JobService jobs;
    private final ResumeService resumes;
    private final ApplicationService applications;
    private final InterviewService interviews;
    private final AnalyticsService analytics;

    public ApplicationController(Config cfg, Store store, JobService jobs, ResumeService resumes,
                                 ApplicationService applications, InterviewService interviews,
                                 AnalyticsService analytics) {
        this.cfg = cfg;
        this.store = store;
        this.jobs = jobs;
        this.resumes = resumes;
        this.applications = applications;
        this.interviews = interviews;
        this.analytics = analytics;
    }

    @GetMapping("/api/dashboard")
    Dashboard dashboard(Request req) {
        User user = req.requireUser();
        List<InterviewDto> ivs = interviews.mine(user).stream().map(InterviewDto::of).toList();
        if (user.isRecruiter()) {
            return new Dashboard(0, List.of(), analytics.recruiter(user), ivs);
        }
        return new Dashboard(resumes.listMine(user).size(), mine(user, ivs), null, ivs);
    }

    /** Candidaturas do candidato, mais recentes primeiro. */
    private List<Mine> mine(User user, List<InterviewDto> ivs) {
        Set<Integer> scheduled = ivs.stream().filter(i -> "scheduled".equals(i.status()))
                .map(InterviewDto::applicationId).collect(Collectors.toSet());
        List<MyApplication> newestFirst = new ArrayList<>(applications.mine(user));
        Collections.reverse(newestFirst);
        return newestFirst.stream().map(m -> new Mine(m.app().id(), m.app().jobId(), m.jobTitle(), m.jobCompany(),
                m.jobLocation(), m.app().status(), m.app().scoreOrZero(), m.app().appliedAt(),
                scheduled.contains(m.app().id()))).toList();
    }

    @GetMapping("/api/applications")
    MinePage list(Request req, @RequestParam(name = "page", required = false) String page) {
        User user = req.requireCandidate();
        List<Mine> all = mine(user, interviews.mine(user).stream().map(InterviewDto::of).toList());
        Slice<Mine> slice = paginate(all, Request.parseInt(page));
        return new MinePage(slice.items(), all.size(), slice.page(), slice.pages());
    }

    @GetMapping("/api/applications/received")
    ReceivedPage received(Request req, @RequestParam(name = "jobId", required = false) String jobId,
                          @RequestParam(name = "status", defaultValue = "") String status,
                          @RequestParam(name = "page", required = false) String page) {
        User user = req.requireRecruiter();
        List<Job> mine = jobs.listOfRecruiter(user);
        Integer wanted = Request.parseInt(jobId);
        Job current;
        if (wanted != null) {
            current = mine.stream().filter(j -> j.id() == wanted).findFirst()
                    .orElseThrow(() -> ApiException.forbidden("Você não tem permissão para ver estas candidaturas"));
        } else {
            current = mine.stream().filter(Job::active).findFirst().orElse(mine.isEmpty() ? null : mine.get(0));
        }
        List<JobApplication> all = current == null ? List.of() : applications.forJob(current.id(), user);
        Map<Integer, List<InterviewDto>> byApplication = interviews.mine(user).stream().map(InterviewDto::of)
                .collect(Collectors.groupingBy(InterviewDto::applicationId));
        Set<Integer> interviewing = byApplication.entrySet().stream()
                .filter(e -> e.getValue().stream().anyMatch(i -> "scheduled".equals(i.status())))
                .map(Map.Entry::getKey).collect(Collectors.toSet());
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("", (long) all.size());
        for (String s : List.of("pending", "reviewed", "interview", "accepted", "rejected")) {
            counts.put(s, all.stream().filter(a -> matches(a, s, interviewing)).count());
        }
        String filter = counts.containsKey(status) ? status : "";
        List<JobApplication> filtered = all.stream().filter(a -> matches(a, filter, interviewing))
                .sorted(Comparator.comparingDouble((JobApplication a) -> a.app().scoreOrZero()).reversed()).toList();
        Slice<JobApplication> slice = paginate(filtered, Request.parseInt(page));
        Map<Integer, Resume> found = store.resumesByIds(slice.items().stream().map(a -> a.app().resumeId()).toList());
        List<Received> items = slice.items().stream().map(ja -> {
            Application a = ja.app();
            Resume resume = found.get(a.resumeId());
            Match m = resume == null ? null : Match.of(MatchService.compute(resume, current));
            return new Received(a.id(), a.jobId(), a.candidateId(), a.resumeId(), ja.candidateName(), a.status(),
                    a.scoreOrZero(), a.appliedAt(), m, byApplication.getOrDefault(a.id(), List.of()));
        }).toList();
        return new ReceivedPage(mine.stream().map(ApplicationController::ref).toList(),
                current == null ? null : ref(current), counts, items, filtered.size(), slice.page(), slice.pages());
    }

    private static JobRef ref(Job j) {
        return new JobRef(j.id(), j.title(), j.active());
    }

    private static boolean matches(JobApplication a, String filter, Set<Integer> interviewing) {
        if (filter.isEmpty()) {
            return true;
        }
        return "interview".equals(filter) ? interviewing.contains(a.app().id()) : a.app().status().equals(filter);
    }

    private static <T> Slice<T> paginate(List<T> all, Integer wanted) {
        int pages = Math.max(1, (all.size() + PER_PAGE - 1) / PER_PAGE);
        int current = Math.min(wanted == null ? 1 : wanted, pages);
        int from = (current - 1) * PER_PAGE;
        return new Slice<>(all.subList(from, Math.min(from + PER_PAGE, all.size())), current, pages);
    }

    @PostMapping("/api/applications/{id}/status")
    Msg status(Request req, @PathVariable("id") String id, @RequestBody Status body) {
        return new Msg(applications.updateStatus(Request.id(id), Dtos.text(body.status()), req.requireRecruiter()));
    }

    @PostMapping("/api/applications/{id}/withdraw")
    Msg withdraw(Request req, @PathVariable("id") String id) {
        applications.withdraw(Request.id(id), req.requireCandidate());
        return new Msg("Candidatura retirada");
    }

    @PostMapping("/api/interviews")
    Msg schedule(Request req, @RequestBody Schedule body) {
        User user = req.requireRecruiter();
        if (body.applicationId() == null) {
            throw ApiException.unprocessable("Selecione uma candidatura");
        }
        interviews.schedule(user, body.applicationId(), parseWhen(Dtos.text(body.scheduledAt())), body.location(),
                body.notes());
        return new Msg("Entrevista agendada com sucesso!");
    }

    @PostMapping("/api/interviews/{id}/complete")
    Msg complete(Request req, @PathVariable("id") String id) {
        interviews.complete(Request.id(id), req.requireRecruiter());
        return new Msg("Entrevista marcada como realizada");
    }

    @PostMapping("/api/interviews/{id}/cancel")
    Msg cancel(Request req, @PathVariable("id") String id) {
        interviews.cancel(Request.id(id), req.requireRecruiter());
        return new Msg("Entrevista cancelada");
    }

    private Instant parseWhen(String text) {
        try {
            return LocalDateTime.parse(text.strip(), DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .atZone(ZoneId.of(cfg.notificationTz())).toInstant();
        } catch (DateTimeParseException e) {
            throw ApiException.unprocessable("scheduled_at: data/hora inválida");
        }
    }
}
