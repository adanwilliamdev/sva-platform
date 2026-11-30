package com.sva.service;

import com.sva.domain.Job;
import com.sva.domain.User;
import com.sva.dto.JobDtos.JobCreate;
import com.sva.repository.JobRepository;
import com.sva.web.ApiException;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class JobService {

    private final JobRepository jobs;
    private final EntityManager em;

    public JobService(JobRepository jobs, EntityManager em) {
        this.jobs = jobs;
        this.em = em;
    }

    public Job create(User recruiter, JobCreate data) {
        Job job = new Job();
        job.setRecruiterId(recruiter.getId());
        job.setTitle(data.title());
        job.setCompany(data.company());
        job.setDescription(data.description());
        job.setRequirements(data.requirements());
        job.setSkillsRequired(data.skillsRequired());
        job.setLocation(data.location());
        job.setSalaryRange(data.salaryRange());
        job.setActive(true);
        return jobs.save(job);
    }

    /** Listagem pública, ordenada por id, com paginação por deslocamento ({@code skip}/{@code limit}). */
    public List<Job> list(int skip, int limit, boolean activeOnly) {
        String jpql = activeOnly
                ? "select j from Job j where j.active = true order by j.id"
                : "select j from Job j order by j.id";
        return em.createQuery(jpql, Job.class).setFirstResult(skip).setMaxResults(limit).getResultList();
    }

    public List<Job> listOfRecruiter(User recruiter) {
        return jobs.findByRecruiterIdOrderByIdAsc(recruiter.getId());
    }

    public Job get(int id) {
        return jobs.findById(id).orElseThrow(() -> ApiException.notFound("Job not found"));
    }

    /** Encerra ({@code false}) ou reabre ({@code true}) uma vaga; só o recrutador dono pode. */
    public String setActive(int id, boolean active, User user) {
        Job job = get(id);
        if (!job.getRecruiterId().equals(user.getId())) {
            throw ApiException.forbidden("Not authorized");
        }
        job.setActive(active);
        jobs.save(job);
        return "Vaga " + (active ? "reativada" : "encerrada") + " com sucesso";
    }
}
