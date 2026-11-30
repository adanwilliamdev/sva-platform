package com.sva.service;

import com.sva.domain.Application;
import com.sva.domain.ApplicationStatus;
import com.sva.domain.User;
import com.sva.dto.AnalyticsDtos.JobSummary;
import com.sva.dto.AnalyticsDtos.RecruiterAnalytics;
import com.sva.dto.AnalyticsDtos.StatusBreakdown;
import com.sva.dto.AnalyticsDtos.TopCandidate;
import com.sva.dto.AnalyticsDtos.TrendPoint;
import com.sva.matcher.AiMatcher;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Dashboard consolidado do recrutador (agregações feitas no banco). */
@Service
public class AnalyticsService {

    private static final String OWN_JOBS = "select j2.id from Job j2 where j2.recruiterId = :rid";

    private final EntityManager em;

    public AnalyticsService(EntityManager em) {
        this.em = em;
    }

    @Transactional(readOnly = true)
    public RecruiterAnalytics recruiter(User recruiter) {
        int rid = recruiter.getId();

        // --- vagas + contagem/média de candidaturas por vaga ---
        List<Object[]> jobRows = em.createQuery("""
                select j.id, j.title, j.company, j.active, count(a.id), coalesce(avg(coalesce(a.compatibilityScore, 0)), 0)
                  from Job j left join Application a on a.jobId = j.id
                 where j.recruiterId = :rid
                 group by j.id, j.title, j.company, j.active
                 order by count(a.id) desc, j.id
                """, Object[].class).setParameter("rid", rid).getResultList();
        List<JobSummary> jobs = new ArrayList<>();
        for (Object[] r : jobRows) {
            jobs.add(new JobSummary(((Number) r[0]).intValue(), (String) r[1], (String) r[2], (Boolean) r[3],
                    ((Number) r[4]).intValue(), AiMatcher.round2(((Number) r[5]).doubleValue())));
        }

        // --- status e score médio ---
        List<Object[]> statusRows = em.createQuery(
                "select a.status, count(a) from Application a where a.jobId in (" + OWN_JOBS + ") group by a.status",
                Object[].class).setParameter("rid", rid).getResultList();
        Map<ApplicationStatus, Integer> counts = new EnumMap<>(ApplicationStatus.class);
        int total = 0;
        for (Object[] r : statusRows) {
            int n = ((Number) r[1]).intValue();
            counts.put((ApplicationStatus) r[0], n);
            total += n;
        }
        int accepted = counts.getOrDefault(ApplicationStatus.ACCEPTED, 0);

        Double avgScore = em.createQuery(
                "select avg(a.compatibilityScore) from Application a where a.jobId in (" + OWN_JOBS + ")", Double.class)
                .setParameter("rid", rid).getSingleResult();

        // --- tendência dos últimos 7 dias (datas em UTC) ---
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate firstDay = today.minusDays(6);
        List<Instant> appliedAt = em.createQuery(
                "select a.appliedAt from Application a where a.jobId in (" + OWN_JOBS + ") and a.appliedAt >= :start",
                Instant.class).setParameter("rid", rid)
                .setParameter("start", firstDay.atStartOfDay().toInstant(ZoneOffset.UTC)).getResultList();
        Map<LocalDate, Integer> perDay = new HashMap<>();
        for (Instant at : appliedAt) {
            perDay.merge(at.atOffset(ZoneOffset.UTC).toLocalDate(), 1, Integer::sum);
        }
        List<TrendPoint> trend = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate day = firstDay.plusDays(i);
            trend.add(new TrendPoint(day.toString(), perDay.getOrDefault(day, 0)));
        }

        // --- melhores candidaturas ---
        List<Object[]> topRows = em.createQuery("""
                select a, u.fullName, j.title
                  from Application a join Job j on j.id = a.jobId left join User u on u.id = a.candidateId
                 where j.recruiterId = :rid
                 order by coalesce(a.compatibilityScore, 0) desc, a.id
                """, Object[].class).setParameter("rid", rid).setMaxResults(5).getResultList();
        List<TopCandidate> top = new ArrayList<>();
        for (Object[] r : topRows) {
            Application a = (Application) r[0];
            String name = (String) r[1];
            top.add(new TopCandidate(a.getId(), name != null && !name.isEmpty() ? name : "Candidato #" + a.getCandidateId(),
                    (String) r[2], a.getJobId(), a.getStatus(),
                    a.getCompatibilityScore() == null ? 0 : a.getCompatibilityScore()));
        }

        return new RecruiterAnalytics(
                jobs.size(),
                (int) jobs.stream().filter(JobSummary::isActive).count(),
                total,
                total > 0 ? AiMatcher.round2((double) accepted / total * 100) : 0,
                avgScore != null ? AiMatcher.round2(avgScore) : 0,
                new StatusBreakdown(
                        counts.getOrDefault(ApplicationStatus.PENDING, 0),
                        counts.getOrDefault(ApplicationStatus.REVIEWED, 0),
                        accepted,
                        counts.getOrDefault(ApplicationStatus.REJECTED, 0)),
                trend,
                jobs.subList(0, Math.min(5, jobs.size())),
                top,
                jobs);
    }
}
