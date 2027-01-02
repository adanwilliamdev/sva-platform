package sva.web;

import java.time.Instant;
import java.util.List;
import sva.db.Model.InterviewView;
import sva.db.Model.Job;
import sva.matcher.AiMatcher.MatchResult;
import sva.service.Lists;
import sva.service.MatchService;

/** Formatos JSON da API. As entidades não são devolvidas direto para não expor dados internos. */
final class Dtos {
    private Dtos() {}

    record Msg(String message) {}

    record JobDto(int id, String title, String company, String description, List<String> requirements,
                  List<String> skills, String location, String salaryRange, boolean active, Instant createdAt) {
        static JobDto of(Job j) {
            return new JobDto(j.id(), j.title(), j.company(), j.description(), Lists.parse(j.requirements()),
                    Lists.parse(j.skillsRequired()), j.location(), j.salaryRange(), j.active(), j.createdAt());
        }
    }

    record Match(double score, String feedback, int total, List<String> matched, List<String> missing) {
        static Match of(MatchResult m) {
            return m == null ? null : new Match(m.score(), m.feedback(), m.breakdown().totalSkills(),
                    m.breakdown().matchedSkillNames(), MatchService.missingSkills(m));
        }
    }

    /** Sem as observações internas do recrutador. */
    record InterviewDto(int id, int applicationId, String jobTitle, String candidateName, Instant scheduledAt,
                        String location, String status) {
        static InterviewDto of(InterviewView v) {
            var i = v.interview();
            return new InterviewDto(i.id(), i.applicationId(), v.jobTitle(), v.candidateName(), i.scheduledAt(),
                    i.location(), i.status());
        }
    }

    static String text(String s) {
        return s == null ? "" : s;
    }
}
