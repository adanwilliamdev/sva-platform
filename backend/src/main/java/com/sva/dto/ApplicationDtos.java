package com.sva.dto;

import com.sva.domain.Application;
import com.sva.domain.ApplicationStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

public final class ApplicationDtos {

    private ApplicationDtos() {
    }

    public record ApplicationCreate(
            @NotNull(message = "Field required") @Min(value = 1, message = "Input should be greater than 0")
            @Max(value = Integer.MAX_VALUE, message = "Input should be less than or equal to 2147483647") Long jobId,
            @NotNull(message = "Field required") @Min(value = 1, message = "Input should be greater than 0")
            @Max(value = Integer.MAX_VALUE, message = "Input should be less than or equal to 2147483647") Long resumeId) {
    }

    public record ApplicationOut(Integer id, Integer jobId, Integer resumeId, Integer candidateId,
                                 ApplicationStatus status, Double compatibilityScore, Instant appliedAt) {
        public static ApplicationOut from(Application a) {
            return new ApplicationOut(a.getId(), a.getJobId(), a.getResumeId(), a.getCandidateId(), a.getStatus(),
                    a.getCompatibilityScore(), a.getAppliedAt());
        }
    }

    /** Candidatura do candidato logado, já com os dados da vaga (evita N+1 no frontend). */
    public record MyApplicationOut(Integer id, Integer jobId, Integer resumeId, Integer candidateId,
                                   ApplicationStatus status, Double compatibilityScore, Instant appliedAt,
                                   String jobTitle, String jobCompany, String jobLocation) {
        public static MyApplicationOut from(Application a, String title, String company, String location) {
            return new MyApplicationOut(a.getId(), a.getJobId(), a.getResumeId(), a.getCandidateId(), a.getStatus(),
                    a.getCompatibilityScore(), a.getAppliedAt(), title, company, location);
        }
    }

    /** Candidatura vista pelo recrutador dono da vaga. */
    public record JobApplicationOut(Integer id, Integer jobId, Integer resumeId, Integer candidateId,
                                    ApplicationStatus status, Double compatibilityScore, Instant appliedAt,
                                    String candidateName) {
        public static JobApplicationOut from(Application a, String candidateName) {
            return new JobApplicationOut(a.getId(), a.getJobId(), a.getResumeId(), a.getCandidateId(), a.getStatus(),
                    a.getCompatibilityScore(), a.getAppliedAt(), candidateName);
        }
    }
}
