package sva.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import sva.db.Model;
import sva.db.Model.*;
import sva.db.Store;
import sva.matcher.AiMatcher;

public final class AnalyticsService {
    private final Store store;

    public AnalyticsService(Store store) {
        this.store = store;
    }

    public RecruiterAnalytics recruiter(User recruiter) {
        int rid = recruiter.id();
        List<JobSummary> jobs = store.jobSummaries(rid).stream()
                .map(j -> new JobSummary(j.jobId(), j.title(), j.company(), j.active(), j.applications(),
                        AiMatcher.round2(j.avgScore()))).toList();
        Map<String, Integer> counts = store.statusCounts(rid);
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        int accepted = counts.getOrDefault(Model.ACCEPTED, 0);
        Double avg = store.averageScore(rid);

        LocalDate firstDay = LocalDate.now(ZoneOffset.UTC).minusDays(6);
        Map<LocalDate, Integer> perDay = new HashMap<>();
        for (Instant at : store.applicationDatesSince(rid, firstDay.atStartOfDay().toInstant(ZoneOffset.UTC))) {
            perDay.merge(at.atOffset(ZoneOffset.UTC).toLocalDate(), 1, Integer::sum);
        }
        List<TrendPoint> trend = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate day = firstDay.plusDays(i);
            trend.add(new TrendPoint(day.toString(), perDay.getOrDefault(day, 0)));
        }
        return new RecruiterAnalytics(
                jobs.size(), (int) jobs.stream().filter(JobSummary::active).count(), total,
                total > 0 ? AiMatcher.round2((double) accepted / total * 100) : 0,
                avg != null ? AiMatcher.round2(avg) : 0,
                new StatusBreakdown(counts.getOrDefault(Model.PENDING, 0), counts.getOrDefault(Model.REVIEWED, 0),
                        accepted, counts.getOrDefault(Model.REJECTED, 0)),
                trend, jobs.subList(0, Math.min(5, jobs.size())), store.topCandidates(rid, 5));
    }
}
