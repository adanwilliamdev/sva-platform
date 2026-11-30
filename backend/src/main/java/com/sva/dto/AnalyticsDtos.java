package com.sva.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.sva.domain.ApplicationStatus;
import java.util.List;

public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record StatusBreakdown(int pending, int reviewed, int accepted, int rejected) {
    }

    /** {@code date} no formato YYYY-MM-DD (UTC). */
    public record TrendPoint(String date, int count) {
    }

    public record JobSummary(Integer jobId, String title, String company, @JsonProperty("is_active") boolean isActive, int applications,
                             double avgScore) {
    }

    public record TopCandidate(Integer applicationId, String candidateName, String jobTitle, Integer jobId,
                               ApplicationStatus status, double compatibilityScore) {
    }

    public record RecruiterAnalytics(int totalJobs, int activeJobs, int totalApplications, double approvalRate,
                                     double avgCompatibilityScore, StatusBreakdown statusBreakdown,
                                     @JsonProperty("applications_trend_7d") List<TrendPoint> applicationsTrend7d, List<JobSummary> topJobs,
                                     List<TopCandidate> topCandidates, List<JobSummary> jobs) {
    }
}
