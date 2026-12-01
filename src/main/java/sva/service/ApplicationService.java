package sva.service;

import java.util.List;
import java.util.Set;
import sva.db.Db;
import sva.db.Model;
import sva.db.Model.*;
import sva.db.Store;
import sva.matcher.AiMatcher;
import sva.matcher.AiMatcher.JobData;
import sva.matcher.AiMatcher.MatchResult;
import sva.matcher.AiMatcher.ResumeData;

public final class ApplicationService {
    private static final String ALREADY_APPLIED = "Already applied";
    private static final Set<String> STATUSES = Set.of(Model.PENDING, Model.REVIEWED, Model.ACCEPTED, Model.REJECTED);

    private final Store store;
    private final Notifier notifier;

    public ApplicationService(Store store, Notifier notifier) {
        this.store = store;
        this.notifier = notifier;
    }

    public Application apply(User candidate, int jobId, int resumeId) {
        if (store.applicationExists(jobId, candidate.id())) {
            throw ApiException.badRequest(ALREADY_APPLIED);
        }
        Resume resume = store.resumeOfUser(resumeId, candidate.id()).orElse(null);
        Job job = store.job(jobId).orElse(null);
        if (resume == null || job == null) {
            throw ApiException.notFound("Resume or Job not found");
        }
        if (!job.active()) {
            throw ApiException.badRequest("Job is not accepting applications");
        }
        MatchResult result = AiMatcher.calculateCompatibility(
                new ResumeData(resume.skills(), resume.experience(), resume.education(), resume.rawText()),
                new JobData(job.title(), job.description(), job.skillsRequired(), job.requirements()));
        Application application;
        try {
            application = store.insertApplication(job.id(), candidate.id(), resume.id(), result.score());
        } catch (RuntimeException e) { // candidaturas simultâneas: a constraint única decide
            if (Db.isIntegrityViolation(e)) {
                throw ApiException.badRequest(ALREADY_APPLIED);
            }
            throw e;
        }
        store.userById(job.recruiterId()).map(User::email).filter(e -> !e.isEmpty())
                .ifPresent(email -> notifier.newApplication(email, candidate.fullName(), job.title(), result.score()));
        return application;
    }

    public List<MyApplication> mine(User user) { return store.applicationsOfCandidate(user.id()); }

    public List<JobApplication> forJob(int jobId, User user) {
        Job job = store.job(jobId).orElseThrow(() -> ApiException.notFound("Job not found"));
        if (job.recruiterId() != user.id()) {
            throw ApiException.forbidden("Not authorized to view these applications");
        }
        return store.applicationsOfJob(jobId).stream().map(ja -> ja.candidateName() != null ? ja
                : new JobApplication(ja.app(), "Candidato #" + ja.app().candidateId())).toList();
    }

    public String updateStatus(int applicationId, String status, User user) {
        if (!STATUSES.contains(status)) {
            throw ApiException.unprocessable("status: valor inválido");
        }
        Application application = store.application(applicationId)
                .orElseThrow(() -> ApiException.notFound("Application not found"));
        Job job = store.job(application.jobId()).orElse(null);
        if (job == null || job.recruiterId() != user.id()) {
            throw ApiException.forbidden("Not authorized");
        }
        store.setApplicationStatus(applicationId, status);
        store.userById(application.candidateId()).map(User::email).filter(e -> !e.isEmpty())
                .ifPresent(email -> notifier.statusChanged(email, job.title(), status));
        return "Application status updated to " + status;
    }
}
