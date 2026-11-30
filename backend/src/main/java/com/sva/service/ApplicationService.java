package com.sva.service;

import com.sva.domain.Application;
import com.sva.domain.ApplicationStatus;
import com.sva.domain.Job;
import com.sva.domain.Resume;
import com.sva.domain.User;
import com.sva.dto.ApplicationDtos.ApplicationCreate;
import com.sva.dto.ApplicationDtos.JobApplicationOut;
import com.sva.dto.ApplicationDtos.MyApplicationOut;
import com.sva.matcher.AiMatcher;
import com.sva.matcher.AiMatcher.JobData;
import com.sva.matcher.AiMatcher.MatchResult;
import com.sva.matcher.AiMatcher.ResumeData;
import com.sva.repository.ApplicationRepository;
import com.sva.repository.JobRepository;
import com.sva.repository.ResumeRepository;
import com.sva.repository.UserRepository;
import com.sva.service.NotificationService.ApplicationStatusChangedEvent;
import com.sva.service.NotificationService.NewApplicationEvent;
import com.sva.web.ApiException;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class ApplicationService {

    private static final String ALREADY_APPLIED = "Already applied";

    private final ApplicationRepository applications;
    private final JobRepository jobs;
    private final ResumeRepository resumes;
    private final UserRepository users;
    private final ApplicationEventPublisher events;

    public ApplicationService(ApplicationRepository applications, JobRepository jobs, ResumeRepository resumes,
                              UserRepository users, ApplicationEventPublisher events) {
        this.applications = applications;
        this.jobs = jobs;
        this.resumes = resumes;
        this.users = users;
        this.events = events;
    }

    public Application apply(User candidate, ApplicationCreate data) {
        int jobId = data.jobId().intValue();
        int resumeId = data.resumeId().intValue();
        if (applications.existsByJobIdAndCandidateId(jobId, candidate.getId())) {
            throw ApiException.badRequest(ALREADY_APPLIED);
        }

        // O currículo precisa ser do próprio candidato (evita usar o currículo de outra pessoa).
        Resume resume = resumes.findByIdAndUserId(resumeId, candidate.getId()).orElse(null);
        Job job = jobs.findById(jobId).orElse(null);
        if (resume == null || job == null) {
            throw ApiException.notFound("Resume or Job not found");
        }
        if (!job.isActive()) {
            throw ApiException.badRequest("Job is not accepting applications");
        }

        MatchResult result = AiMatcher.calculateCompatibility(
                new ResumeData(resume.getSkills(), resume.getExperience(), resume.getEducation(), resume.getRawText()),
                new JobData(job.getTitle(), job.getDescription(), job.getSkillsRequired(), job.getRequirements()));

        Application application = new Application();
        application.setJobId(job.getId());
        application.setResumeId(resume.getId());
        application.setCandidateId(candidate.getId());
        application.setCompatibilityScore(result.score());
        application.setStatus(ApplicationStatus.PENDING);
        try {
            application = applications.saveAndFlush(application);
        } catch (DataIntegrityViolationException e) { // candidaturas simultâneas: a constraint única decide
            throw ApiException.badRequest(ALREADY_APPLIED);
        }

        users.findById(job.getRecruiterId()).map(User::getEmail).filter(email -> !email.isEmpty())
                .ifPresent(email -> events.publishEvent(
                        new NewApplicationEvent(email, candidate.getFullName(), job.getTitle(), result.score())));
        return application;
    }

    /** Candidaturas do usuário logado, já com título/empresa/local da vaga. */
    public List<MyApplicationOut> mine(User user) {
        return applications.findMineWithJob(user.getId()).stream()
                .map(r -> MyApplicationOut.from((Application) r[0], (String) r[1], (String) r[2], (String) r[3]))
                .toList();
    }

    public List<JobApplicationOut> forJob(int jobId, User user) {
        Job job = jobs.findById(jobId).orElseThrow(() -> ApiException.notFound("Job not found"));
        if (!job.getRecruiterId().equals(user.getId())) {
            throw ApiException.forbidden("Not authorized to view these applications");
        }
        return applications.findByJobWithCandidateName(jobId).stream()
                .map(r -> {
                    Application a = (Application) r[0];
                    String name = (String) r[1];
                    return JobApplicationOut.from(a, name != null ? name : "Candidato #" + a.getCandidateId());
                })
                .toList();
    }

    public String updateStatus(int applicationId, ApplicationStatus status, User user) {
        Application application = applications.findById(applicationId)
                .orElseThrow(() -> ApiException.notFound("Application not found"));
        Job job = jobs.findById(application.getJobId()).orElse(null);
        if (job == null || !job.getRecruiterId().equals(user.getId())) {
            throw ApiException.forbidden("Not authorized");
        }

        application.setStatus(status);
        applications.save(application);

        users.findById(application.getCandidateId()).map(User::getEmail).filter(email -> !email.isEmpty())
                .ifPresent(email -> events.publishEvent(
                        new ApplicationStatusChangedEvent(email, job.getTitle(), status.value())));
        return "Application status updated to " + status.value();
    }
}
