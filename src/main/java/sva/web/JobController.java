package sva.web;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sva.db.Model.Application;
import sva.db.Model.Job;
import sva.db.Model.Page;
import sva.db.Model.Resume;
import sva.db.Model.User;
import sva.service.ApiException;
import sva.service.ApplicationService;
import sva.service.JobService;
import sva.service.Lists;
import sva.service.MatchService;
import sva.service.ResumeService;
import sva.web.Dtos.JobDto;
import sva.web.Dtos.Match;
import sva.web.Dtos.Msg;

/** Busca, detalhe, publicação, edição e candidatura. */
@RestController
public class JobController {
    record JobPage(List<JobDto> items, int total, int page, int pages, Set<Integer> applied, Set<Integer> owned) {}
    record Detail(JobDto job, boolean owner, String appliedStatus, Match preview) {}
    record JobForm(String title, String company, String description, String requirements, String skills,
                   String location, String salaryRange) {}
    record Apply(int resumeId) {}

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

    @GetMapping("/api/jobs")
    JobPage list(Request req, @RequestParam(name = "q", defaultValue = "") String q,
                 @RequestParam(name = "location", defaultValue = "") String location,
                 @RequestParam(name = "page", required = false) String page,
                 @RequestParam(name = "salary", required = false) String salary,
                 @RequestParam(name = "sort", defaultValue = "") String sort) {
        User user = req.user();
        List<Resume> mine = List.of();
        Set<Integer> applied = Set.of();
        if (user != null && user.isCandidate()) {
            mine = resumes.listMine(user);
            applied = applications.mine(user).stream().map(m -> m.app().jobId()).collect(Collectors.toSet());
        }
        Integer wanted = Request.parseInt(page);
        Page<Job> result = jobs.search(q, location, wanted == null ? 1 : wanted, Request.parseInt(salary),
                "match".equals(sort) ? mine : List.of());
        Set<Integer> owned = result.items().stream()
                .filter(j -> user != null && j.recruiterId() == user.id()).map(Job::id).collect(Collectors.toSet());
        return new JobPage(result.items().stream().map(JobDto::of).toList(), result.total(), result.page(),
                result.pages(), applied, owned);
    }

    @GetMapping("/api/jobs/{id}")
    Detail detail(Request req, @PathVariable("id") String id,
                  @RequestParam(name = "resumeId", required = false) String resumeId) {
        User user = req.user();
        Job job = jobs.get(Request.id(id));
        String status = null;
        Match preview = null;
        if (user != null && user.isCandidate()) {
            status = applications.mine(user).stream().filter(m -> m.app().jobId() == job.id())
                    .map(m -> m.app().status()).findFirst().orElse(null);
            Integer selected = Request.parseInt(resumeId);
            if (selected != null && status == null) {
                preview = Match.of(match.preview(user, job.id(), selected));
            }
        }
        return new Detail(JobDto.of(job), user != null && job.recruiterId() == user.id(), status, preview);
    }

    @PostMapping("/api/jobs/{id}/apply")
    Msg apply(Request req, @PathVariable("id") String id, @RequestBody Apply body) {
        Application a = applications.apply(req.requireCandidate(), Request.id(id), body.resumeId());
        return new Msg("Candidatura enviada! Compatibilidade: " + Math.round(a.scoreOrZero()) + "%");
    }

    @PostMapping("/api/jobs/{id}/close")
    Msg close(Request req, @PathVariable("id") String id) {
        return new Msg(jobs.setActive(Request.id(id), false, req.requireRecruiter()));
    }

    @PostMapping("/api/jobs/{id}/reopen")
    Msg reopen(Request req, @PathVariable("id") String id) {
        return new Msg(jobs.setActive(Request.id(id), true, req.requireRecruiter()));
    }

    @PostMapping("/api/jobs")
    Msg create(Request req, @RequestBody JobForm f) {
        User user = req.requireRecruiter();
        JobService.requireApproved(user);
        jobs.create(user, f.title(), f.company(), f.description(), Lists.linesToJson(Dtos.text(f.requirements())),
                Lists.csvToJson(Dtos.text(f.skills())), f.location(), f.salaryRange());
        return new Msg("Vaga publicada com sucesso! 🎉");
    }

    @PostMapping("/api/jobs/{id}/edit")
    Msg edit(Request req, @PathVariable("id") String id, @RequestBody JobForm f) {
        User user = req.requireRecruiter();
        int jobId = Request.id(id);
        if (jobs.get(jobId).recruiterId() != user.id()) {
            throw ApiException.forbidden("Você não tem permissão para esta ação");
        }
        jobs.update(jobId, user, f.title(), f.company(), f.description(),
                Lists.linesToJson(Dtos.text(f.requirements())), Lists.csvToJson(Dtos.text(f.skills())),
                f.location(), f.salaryRange());
        return new Msg("Vaga atualizada com sucesso!");
    }
}
