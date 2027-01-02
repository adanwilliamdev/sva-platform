package sva.service;

import java.util.List;
import java.util.Set;
import sva.db.Db;
import sva.db.Model;
import sva.db.Model.*;
import sva.db.Store;
import sva.matcher.AiMatcher.MatchResult;

public final class ApplicationService {
    private static final String ALREADY_APPLIED = "Você já se candidatou a esta vaga";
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
            throw ApiException.notFound("Currículo ou vaga não encontrados");
        }
        if (!job.active()) {
            throw ApiException.badRequest("Esta vaga não está aceitando candidaturas");
        }
        MatchResult result = MatchService.compute(resume, job);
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
        Job job = store.job(jobId).orElseThrow(() -> ApiException.notFound("Vaga não encontrada"));
        if (job.recruiterId() != user.id()) {
            throw ApiException.forbidden("Você não tem permissão para ver estas candidaturas");
        }
        return store.applicationsOfJob(jobId).stream().map(ja -> ja.candidateName() != null ? ja
                : new JobApplication(ja.app(), "Candidato #" + ja.app().candidateId())).toList();
    }

    /** pending → reviewed|rejected; reviewed → accepted|rejected; accepted/rejected são finais. */
    public static boolean canTransition(String from, String to) {
        return switch (from) {
            case Model.PENDING -> Model.REVIEWED.equals(to) || Model.REJECTED.equals(to);
            case Model.REVIEWED -> Model.ACCEPTED.equals(to) || Model.REJECTED.equals(to);
            default -> false;
        };
    }

    /** O candidato retira a própria candidatura (se não aprovada e sem entrevistas). */
    public void withdraw(int applicationId, User user) {
        Application application = store.application(applicationId)
                .orElseThrow(() -> ApiException.notFound("Candidatura não encontrada"));
        if (application.candidateId() != user.id()) {
            throw ApiException.forbidden("Você não tem permissão para esta ação");
        }
        if (Model.ACCEPTED.equals(application.status())) {
            throw ApiException.conflict("Candidaturas aprovadas não podem ser retiradas.");
        }
        if (store.interviewCountOfApplication(applicationId) > 0) {
            throw ApiException.conflict("Há entrevista ligada a esta candidatura. Fale com o recrutador.");
        }
        store.deleteApplication(applicationId);
    }

    public String updateStatus(int applicationId, String status, User user) {
        if (!STATUSES.contains(status)) {
            throw ApiException.unprocessable("status: valor inválido");
        }
        Application application = store.application(applicationId)
                .orElseThrow(() -> ApiException.notFound("Candidatura não encontrada"));
        Job job = store.job(application.jobId()).orElse(null);
        if (job == null || job.recruiterId() != user.id()) {
            throw ApiException.forbidden("Você não tem permissão para esta ação");
        }
        if (!canTransition(application.status(), status)) {
            throw ApiException.conflict("Não é possível mudar a candidatura de “"
                    + application.status() + "” para “" + status + "”.");
        }
        if (!store.setApplicationStatus(applicationId, application.status(), status)) {
            throw ApiException.conflict("A candidatura mudou enquanto você a avaliava. Recarregue a página.");
        }
        store.userById(application.candidateId()).map(User::email).filter(e -> !e.isEmpty())
                .ifPresent(email -> notifier.statusChanged(email, job.title(), status));
        return "Status da candidatura atualizado";
    }
}
