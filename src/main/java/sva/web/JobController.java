package sva.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import sva.db.Model.*;
import sva.service.*;
import sva.view.Format;
import sva.view.JobViews;

/** Busca, detalhe, publicação, edição e candidatura. */
@Controller
public class JobController {
    private final JobService jobs;
    private final ResumeService resumes;
    private final ApplicationService applications;
    private final MatchService match;

    public JobController(JobService jobs, ResumeService resumes, ApplicationService applications, MatchService match) {
        this.jobs = jobs;
        this.resumes = resumes;
        this.applications = applications;
        this.match = match;
    }

    @GetMapping("/jobs")
    ResponseEntity<String> list(Request req, @RequestParam(name = "q", defaultValue = "") String q,
                                @RequestParam(name = "location", defaultValue = "") String location,
                                @RequestParam(name = "page", required = false) String page,
                                @RequestParam(name = "salary", required = false) String salary,
                                @RequestParam(name = "sort", defaultValue = "") String sort) {
        User user = req.user();
        List<Resume> mine = List.of();
        Set<Integer> applied = new HashSet<>();
        if (user != null && user.isCandidate()) {
            mine = resumes.listMine(user);
            applications.mine(user).forEach(m -> applied.add(m.app().jobId()));
        }
        Integer wanted = Request.parseInt(page);
        Page<Job> result = jobs.search(q, location, wanted == null ? 1 : wanted, Request.parseInt(salary),
                "match".equals(sort) ? mine : List.of());
        return Web.html(JobViews.jobs(req, result, mine, applied));
    }

    @GetMapping("/jobs/{id}")
    ResponseEntity<String> detail(Request req, @PathVariable("id") String id,
                                  @RequestParam(name = "resume_id", required = false) String resumeId) {
        User user = req.user();
        Job job = jobs.get(Request.id(id));
        List<Resume> mine = List.of();
        String appliedStatus = null;
        Integer selected = null;
        sva.matcher.AiMatcher.MatchResult preview = null;
        if (user != null && user.isCandidate()) {
            mine = resumes.listMine(user);
            appliedStatus = applications.mine(user).stream().filter(m -> m.app().jobId() == job.id())
                    .map(m -> m.app().status()).findFirst().orElse(null);
            selected = Request.parseInt(resumeId);
            if (selected != null && appliedStatus == null) {
                preview = match.preview(user, job.id(), selected);
            }
        }
        return Web.html(JobViews.jobDetail(req, job, mine, appliedStatus, selected, preview));
    }

    @PostMapping("/jobs/{id}/apply")
    ResponseEntity<String> apply(Request req, HttpServletRequest http, @PathVariable("id") String id,
                                 @RequestParam(name = "resume_id", required = false) String resumeId) {
        User user = req.requireCandidate();
        Integer resume = Request.parseInt(resumeId);
        if (resume == null) {
            throw ApiException.unprocessable("resume_id: selecione um currículo");
        }
        Application a = applications.apply(user, Request.id(id), resume);
        return Web.ok(http, "/jobs", "Candidatura enviada! Compatibilidade: " + Format.pct(a.scoreOrZero()) + "%");
    }

    @PostMapping("/jobs/{id}/close")
    ResponseEntity<String> close(Request req, HttpServletRequest http, @PathVariable("id") String id) {
        return toggle(req, http, Request.id(id), false);
    }

    @PostMapping("/jobs/{id}/reopen")
    ResponseEntity<String> reopen(Request req, HttpServletRequest http, @PathVariable("id") String id) {
        return toggle(req, http, Request.id(id), true);
    }

    private ResponseEntity<String> toggle(Request req, HttpServletRequest http, int id, boolean active) {
        String message = jobs.setActive(id, active, req.requireRecruiter());
        return Web.ok(http, "/applications?jobId=" + id, message);
    }

    @GetMapping("/post-job")
    ResponseEntity<String> postForm(Request req) {
        JobService.requireApproved(req.requireRecruiter());
        return Web.html(JobViews.postJob(req, Map.of(), null));
    }

    @PostMapping("/post-job")
    ResponseEntity<String> post(Request req, HttpServletRequest http, @RequestParam Map<String, String> v) {
        User user = req.requireRecruiter();
        try {
            jobs.create(user, v.get("title"), v.get("company"), v.get("description"),
                    Lists.linesToJson(v.getOrDefault("requirements", "")),
                    Lists.csvToJson(v.getOrDefault("skills_required", "")), v.get("location"), v.get("salary_range"));
            return Web.ok(http, "/dashboard", "Vaga publicada com sucesso! 🎉");
        } catch (ApiException e) {
            return Web.html(e.status(), JobViews.postJob(req, v, e.getMessage()));
        }
    }

    @GetMapping("/jobs/{id}/edit")
    ResponseEntity<String> editForm(Request req, @PathVariable("id") String id) {
        User user = req.requireRecruiter();
        Job job = jobs.get(Request.id(id));
        if (job.recruiterId() != user.id()) {
            throw ApiException.forbidden("Você não tem permissão para esta ação");
        }
        return Web.html(JobViews.editJob(req, job, JobViews.jobValues(job), null));
    }

    @PostMapping("/jobs/{id}/edit")
    ResponseEntity<String> edit(Request req, HttpServletRequest http, @PathVariable("id") String id,
                                @RequestParam Map<String, String> v) {
        User user = req.requireRecruiter();
        int jobId = Request.id(id);
        try {
            jobs.update(jobId, user, v.get("title"), v.get("company"), v.get("description"),
                    Lists.linesToJson(v.getOrDefault("requirements", "")),
                    Lists.csvToJson(v.getOrDefault("skills_required", "")), v.get("location"), v.get("salary_range"));
            return Web.ok(http, "/jobs/" + jobId, "Vaga atualizada com sucesso!");
        } catch (ApiException e) {
            if (e.status() == 422) {
                return Web.html(e.status(), JobViews.editJob(req, jobs.get(jobId), v, e.getMessage()));
            }
            throw e;
        }
    }
}
