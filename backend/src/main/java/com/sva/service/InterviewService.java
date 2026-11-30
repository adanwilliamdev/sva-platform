package com.sva.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.sva.domain.Application;
import com.sva.domain.Interview;
import com.sva.domain.InterviewStatus;
import com.sva.domain.Job;
import com.sva.domain.User;
import com.sva.domain.UserType;
import com.sva.dto.InterviewDtos;
import com.sva.dto.InterviewDtos.InterviewCreate;
import com.sva.dto.InterviewDtos.InterviewOut;
import com.sva.repository.ApplicationRepository;
import com.sva.repository.InterviewRepository;
import com.sva.repository.JobRepository;
import com.sva.repository.UserRepository;
import com.sva.service.NotificationService.InterviewScheduledEvent;
import com.sva.web.ApiException;
import java.util.List;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

@Service
public class InterviewService {

    private final InterviewRepository interviews;
    private final ApplicationRepository applications;
    private final JobRepository jobs;
    private final UserRepository users;
    private final ApplicationEventPublisher events;

    public InterviewService(InterviewRepository interviews, ApplicationRepository applications, JobRepository jobs,
                            UserRepository users, ApplicationEventPublisher events) {
        this.interviews = interviews;
        this.applications = applications;
        this.jobs = jobs;
        this.users = users;
        this.events = events;
    }

    public InterviewOut schedule(User recruiter, InterviewCreate data) {
        Application application = applications.findById(data.applicationId().intValue())
                .orElseThrow(() -> ApiException.notFound("Application not found"));
        Job job = jobs.findById(application.getJobId()).orElse(null);
        if (job == null || !job.getRecruiterId().equals(recruiter.getId())) {
            throw ApiException.forbidden("Not authorized for this application");
        }

        Interview interview = new Interview();
        interview.setApplicationId(application.getId());
        interview.setJobId(job.getId());
        interview.setCandidateId(application.getCandidateId());
        interview.setRecruiterId(recruiter.getId());
        interview.setScheduledAt(data.scheduledAt());
        interview.setLocation(data.location());
        interview.setNotes(data.notes());
        interview.setStatus(InterviewStatus.SCHEDULED);
        interview = interviews.save(interview);

        Optional<User> candidate = users.findById(application.getCandidateId());
        candidate.ifPresent(c -> events.publishEvent(
                new InterviewScheduledEvent(c.getEmail(), job.getTitle(), data.scheduledAt(), data.location())));
        return InterviewOut.from(interview, job.getTitle(), candidate.map(User::getFullName).orElse(null));
    }

    /** Entrevistas do usuário logado (como candidato ou como recrutador). */
    public List<InterviewOut> mine(User user) {
        List<Object[]> rows = user.getUserType() == UserType.RECRUITER
                ? interviews.findAsRecruiter(user.getId())
                : interviews.findAsCandidate(user.getId());
        return rows.stream().map(r -> InterviewOut.from((Interview) r[0], (String) r[1], (String) r[2])).toList();
    }

    /**
     * Atualização parcial: só os campos presentes no JSON são alterados; um {@code null} explícito em
     * {@code location}/{@code notes} limpa o campo (já {@code scheduled_at}/{@code status} não aceitam null).
     */
    public InterviewOut update(int id, JsonNode body, User user) {
        Interview interview = interviews.findById(id).orElseThrow(() -> ApiException.notFound("Interview not found"));
        if (!interview.getRecruiterId().equals(user.getId())) {
            throw ApiException.forbidden("Not authorized");
        }
        if (!body.isObject()) {
            throw ApiException.unprocessable("Input should be a valid dictionary");
        }

        if (body.has("scheduled_at")) {
            JsonNode node = body.get("scheduled_at");
            if (node.isNull()) {
                throw ApiException.unprocessable("scheduled_at: não pode ser nulo");
            }
            try {
                interview.setScheduledAt(InterviewDtos.parseInstant(node.asText()));
            } catch (IllegalArgumentException e) {
                throw ApiException.unprocessable("scheduled_at: data/hora inválida");
            }
        }
        if (body.has("status")) {
            JsonNode node = body.get("status");
            if (node.isNull()) {
                throw ApiException.unprocessable("status: não pode ser nulo");
            }
            interview.setStatus(InterviewStatus.parse(node.asText()).orElseThrow(() -> ApiException.unprocessable(
                    "status: Input should be 'scheduled', 'completed' or 'cancelled'")));
        }
        if (body.has("location")) {
            interview.setLocation(textOrNull(body.get("location")));
        }
        if (body.has("notes")) {
            interview.setNotes(textOrNull(body.get("notes")));
        }
        interviews.save(interview);
        return load(interview);
    }

    public String cancel(int id, User user) {
        Interview interview = interviews.findById(id).orElseThrow(() -> ApiException.notFound("Interview not found"));
        if (!interview.getRecruiterId().equals(user.getId())) {
            throw ApiException.forbidden("Not authorized");
        }
        interview.setStatus(InterviewStatus.CANCELLED);
        interviews.save(interview);
        return "Interview cancelled";
    }

    private InterviewOut load(Interview interview) {
        String jobTitle = jobs.findById(interview.getJobId()).map(Job::getTitle).orElse(null);
        String candidateName = users.findById(interview.getCandidateId()).map(User::getFullName).orElse(null);
        return InterviewOut.from(interview, jobTitle, candidateName);
    }

    private static String textOrNull(JsonNode node) {
        return node == null || node.isNull() ? null : node.asText();
    }
}
