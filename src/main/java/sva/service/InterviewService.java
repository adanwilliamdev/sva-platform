package sva.service;

import java.time.Instant;
import java.util.List;
import sva.db.Db;
import sva.db.Model;
import sva.db.Model.*;
import sva.db.Store;

public final class InterviewService {
    private static final String ALREADY_SCHEDULED =
            "Já existe uma entrevista agendada para esta candidatura. Cancele-a para remarcar.";
    private static final String ALREADY_CLOSED = "Esta entrevista já foi encerrada.";

    private final Store store;
    private final Notifier notifier;

    public InterviewService(Store store, Notifier notifier) {
        this.store = store;
        this.notifier = notifier;
    }

    public Interview schedule(User recruiter, int applicationId, Instant when, String location, String notes) {
        Application application = store.application(applicationId)
                .orElseThrow(() -> ApiException.notFound("Candidatura não encontrada"));
        Job job = store.job(application.jobId()).orElse(null);
        if (job == null || job.recruiterId() != recruiter.id()) {
            throw ApiException.forbidden("Você não tem permissão para esta candidatura");
        }
        if (when.isBefore(Instant.now().minusSeconds(300))) {
            throw ApiException.unprocessable("scheduled_at: a data da entrevista deve estar no futuro");
        }
        if (Model.REJECTED.equals(application.status()) || Model.PENDING.equals(application.status())) {
            throw ApiException.conflict("Só é possível agendar entrevista para candidaturas em análise ou aprovadas.");
        }
        if (location != null && location.length() > 500) {
            throw ApiException.unprocessable("location: no máximo 500 caracteres");
        }
        Limits.check("notes", notes, Limits.SHORT_TEXT);
        if (store.hasScheduledInterview(application.id())) {
            throw ApiException.conflict(ALREADY_SCHEDULED);
        }
        Interview interview;
        try {
            interview = store.insertInterview(application.id(), job.id(), application.candidateId(),
                    recruiter.id(), when, Lists.blankToNull(location), Lists.blankToNull(notes));
        } catch (RuntimeException e) { // agendamentos simultâneos: o índice único decide
            if (Db.isIntegrityViolation(e)) {
                throw ApiException.conflict(ALREADY_SCHEDULED);
            }
            throw e;
        }
        store.userById(application.candidateId()).ifPresent(c ->
                notifier.interviewScheduled(c.email(), job.title(), when, interview.location()));
        return interview;
    }

    public List<InterviewView> mine(User user) { return store.interviewsOf(user.id(), user.isRecruiter()); }

    public String cancel(int id, User user) {
        Interview interview = store.interview(id).orElseThrow(() -> ApiException.notFound("Entrevista não encontrada"));
        if (interview.recruiterId() != user.id()) {
            throw ApiException.forbidden("Você não tem permissão para esta ação");
        }
        if (!store.closeInterview(id, Model.CANCELLED)) {
            throw ApiException.conflict(ALREADY_CLOSED);
        }
        return "Interview cancelled";
    }

    public String complete(int id, User user) {
        Interview interview = store.interview(id).orElseThrow(() -> ApiException.notFound("Entrevista não encontrada"));
        if (interview.recruiterId() != user.id()) {
            throw ApiException.forbidden("Você não tem permissão para esta ação");
        }
        if (!store.closeInterview(id, Model.COMPLETED)) {
            throw ApiException.conflict(ALREADY_CLOSED);
        }
        return "Interview completed";
    }
}
