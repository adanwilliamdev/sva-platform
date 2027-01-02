package sva.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import sva.Config;
import sva.db.Model.*;
import sva.db.Store;
import sva.service.*;
import sva.view.ApplicationViews;
import sva.view.DashboardViews;
import sva.view.Format;
import sva.view.Layout;

/** Painéis, candidaturas e entrevistas. */
@Controller
public class ApplicationController {
    private static final int PER_PAGE = 20;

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

    @GetMapping("/dashboard")
    ResponseEntity<String> dashboard(Request req) {
        User user = req.requireUser();
        if (user.isRecruiter()) {
            return Web.html(DashboardViews.recruiterDashboard(req, analytics.recruiter(user), interviews.mine(user)));
        }
        return Web.html(DashboardViews.candidateDashboard(req, resumes.listMine(user), applications.mine(user),
                interviews.mine(user)));
    }

    @GetMapping("/applications")
    ResponseEntity<String> list(Request req, @RequestParam(name = "jobId", required = false) String jobId,
                                @RequestParam(name = "status", defaultValue = "") String status,
                                @RequestParam(name = "page", required = false) String page) {
        User user = req.requireUser();
        Integer wantedPage = Request.parseInt(page);
        if (user.isCandidate()) {
            List<MyApplication> newestFirst = new ArrayList<>(applications.mine(user));
            Collections.reverse(newestFirst);
            Page<MyApplication> slice = paginate(newestFirst, wantedPage);
            Set<Integer> interviewing = interviews.mine(user).stream()
                    .filter(iv -> "scheduled".equals(iv.interview().status())).map(iv -> iv.interview().applicationId())
                    .collect(Collectors.toSet());
            return Web.html(ApplicationViews.candidateApplications(req, slice.items(), interviewing, slice.total(),
                    Layout.pageNav("/applications?page=", slice)));
        }
        List<Job> mine = jobs.listOfRecruiter(user);
        Integer wanted = Request.parseInt(jobId);
        Job current;
        if (wanted != null) {
            current = mine.stream().filter(j -> j.id() == wanted).findFirst()
                    .orElseThrow(() -> ApiException.forbidden("Você não tem permissão para ver estas candidaturas"));
        } else {
            current = mine.stream().filter(Job::active).findFirst().orElse(mine.isEmpty() ? null : mine.get(0));
        }
        String filter = Set.of("pending", "reviewed", "interview", "accepted", "rejected").contains(status) ? status : "";
        List<JobApplication> all = current == null ? List.of() : applications.forJob(current.id(), user);
        Map<Integer, List<InterviewView>> byApplication = interviews.mine(user).stream()
                .collect(Collectors.groupingBy(iv -> iv.interview().applicationId()));
        List<JobApplication> filtered = all.stream()
                .filter(ja -> filter.isEmpty() || (filter.equals("interview")
                        ? byApplication.getOrDefault(ja.app().id(), List.of()).stream()
                                .anyMatch(iv -> "scheduled".equals(iv.interview().status()))
                        : ja.app().status().equals(filter)))
                .sorted(Comparator.comparingDouble((JobApplication ja) -> ja.app().scoreOrZero()).reversed())
                .toList();
        Page<JobApplication> slice = paginate(filtered, wantedPage);
        Map<Integer, Resume> found = store.resumesByIds(slice.items().stream().map(ja -> ja.app().resumeId()).toList());
        Map<Integer, sva.matcher.AiMatcher.MatchResult> matches = new HashMap<>();
        for (JobApplication ja : slice.items()) {
            Resume resume = found.get(ja.app().resumeId());
            if (resume != null) {
                matches.put(ja.app().id(), MatchService.compute(resume, current));
            }
        }
        String base = current == null ? "" : "/applications?jobId=" + current.id()
                + (filter.isEmpty() ? "" : "&status=" + filter) + "&page=";
        return Web.html(ApplicationViews.recruiterApplications(req, mine, current, slice.items(), all, filter,
                byApplication, matches, cfg.notificationTz(), slice.total(), Layout.pageNav(base, slice)));
    }

    private static <T> Page<T> paginate(List<T> all, Integer wanted) {
        int pages = Math.max(1, (all.size() + PER_PAGE - 1) / PER_PAGE);
        int current = Math.min(wanted == null ? 1 : wanted, pages);
        int from = (current - 1) * PER_PAGE;
        return new Page<>(all.subList(from, Math.min(from + PER_PAGE, all.size())), all.size(), current, PER_PAGE,
                "", "");
    }

    @PostMapping("/applications/{id}/status")
    ResponseEntity<String> status(Request req, HttpServletRequest http, @PathVariable("id") String id,
                                  @RequestParam(name = "status", defaultValue = "") String status) {
        String message = applications.updateStatus(Request.id(id), status, req.requireRecruiter());
        return Web.ok(http, Web.back(http, "/applications"), message);
    }

    @PostMapping("/applications/{id}/withdraw")
    ResponseEntity<String> withdraw(Request req, HttpServletRequest http, @PathVariable("id") String id) {
        applications.withdraw(Request.id(id), req.requireCandidate());
        return Web.ok(http, Web.back(http, "/applications"), "Candidatura retirada");
    }

    @PostMapping("/interviews")
    ResponseEntity<String> schedule(Request req, HttpServletRequest http,
                                    @RequestParam(name = "application_id", required = false) String applicationId,
                                    @RequestParam(name = "scheduled_at", defaultValue = "") String when,
                                    @RequestParam(name = "location", required = false) String location,
                                    @RequestParam(name = "notes", required = false) String notes) {
        User user = req.requireRecruiter();
        Integer application = Request.parseInt(applicationId);
        if (application == null) {
            throw ApiException.unprocessable("Selecione uma candidatura");
        }
        interviews.schedule(user, application, parseWhen(when), location, notes);
        return Web.ok(http, Web.back(http, "/applications"), "Entrevista agendada com sucesso!");
    }

    @PostMapping("/interviews/{id}/complete")
    ResponseEntity<String> complete(Request req, HttpServletRequest http, @PathVariable("id") String id) {
        interviews.complete(Request.id(id), req.requireRecruiter());
        return Web.ok(http, Web.back(http, "/dashboard"), "Entrevista marcada como realizada");
    }

    @PostMapping("/interviews/{id}/cancel")
    ResponseEntity<String> cancel(Request req, HttpServletRequest http, @PathVariable("id") String id) {
        interviews.cancel(Request.id(id), req.requireRecruiter());
        return Web.ok(http, Web.back(http, "/dashboard"), "Entrevista cancelada");
    }

    private static Instant parseWhen(String text) {
        try {
            return LocalDateTime.parse(text.strip(), DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .atZone(Format.zone()).toInstant();
        } catch (DateTimeParseException e) {
            throw ApiException.unprocessable("scheduled_at: data/hora inválida");
        }
    }
}
