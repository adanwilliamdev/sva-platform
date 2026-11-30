package com.sva.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sva.domain.Application;
import com.sva.domain.ApplicationStatus;
import com.sva.domain.Job;
import com.sva.domain.Resume;
import com.sva.domain.User;
import com.sva.domain.UserType;
import com.sva.matcher.AiMatcher;
import com.sva.matcher.AiMatcher.JobData;
import com.sva.matcher.AiMatcher.MatchResult;
import com.sva.matcher.AiMatcher.ResumeData;
import com.sva.repository.ApplicationRepository;
import com.sva.repository.JobRepository;
import com.sva.repository.ResumeRepository;
import com.sva.repository.UserRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Popula o banco com usuários e vagas de demonstração quando {@code RUN_SEED=true}.
 * Idempotente: só popula se o usuário demo ainda não existir.
 */
@Component
@ConditionalOnProperty(name = "sva.run-seed", havingValue = "true")
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private static final List<String> CANDIDATE_SKILLS =
            List.of("Java", "Spring Boot", "React", "SQL", "JavaScript", "Docker", "AWS");

    private record DemoJob(String title, String company, String description, List<String> skills,
                           List<String> requirements, String location, String salaryRange) {
    }

    private static final List<DemoJob> DEMO_JOBS = List.of(
            new DemoJob("Desenvolvedor Java Full Stack", "TechNova Solutions",
                    "Vaga para desenvolvedor Java com Spring Boot e React",
                    List.of("Java", "Spring Boot", "React", "SQL"),
                    List.of("Experiência com Java 8+", "Conhecimento em Spring Boot"),
                    "Remoto", "R$ 8.000 - R$ 12.000"),
            new DemoJob("Desenvolvedor Python Pleno", "DataLab",
                    "Vaga para desenvolvedor Python com Django",
                    List.of("Python", "Django", "PostgreSQL"),
                    List.of("Experiência com Django", "Conhecimento em PostgreSQL"),
                    "São Paulo", "R$ 7.000 - R$ 10.000"),
            new DemoJob("Analista de Dados", "DataCorp",
                    "Vaga para analista de dados com SQL e Python",
                    List.of("SQL", "Python", "Power BI"),
                    List.of("Experiência com SQL", "Conhecimento em Power BI"),
                    "Remoto", "R$ 6.000 - R$ 9.000"));

    private final UserRepository users;
    private final ResumeRepository resumes;
    private final JobRepository jobs;
    private final ApplicationRepository applications;
    private final BCryptPasswordEncoder encoder;
    private final ObjectMapper mapper;

    public DataSeeder(UserRepository users, ResumeRepository resumes, JobRepository jobs,
                      ApplicationRepository applications, BCryptPasswordEncoder encoder, ObjectMapper mapper) {
        this.users = users;
        this.resumes = resumes;
        this.jobs = jobs;
        this.applications = applications;
        this.encoder = encoder;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws JsonProcessingException {
        if (users.findByUsername("recrutador").isPresent()) {
            log.info("⚠️ Banco já populado. Pulando seed...");
            return;
        }

        String passwordHash = encoder.encode("123456");
        User recruiter = users.save(user("recrutador", "recrutador@teste.com", "Recrutador Teste", passwordHash, UserType.RECRUITER));
        User candidate = users.save(user("adan", "adan@teste.com", "Adan William", passwordHash, UserType.CANDIDATE));

        Resume resume = new Resume();
        resume.setUserId(candidate.getId());
        resume.setTitle("Desenvolvedor Java");
        resume.setSkills(mapper.writeValueAsString(CANDIDATE_SKILLS));
        resume.setExperience(mapper.writeValueAsString(List.of("Empresa XPTO - Desenvolvedor Java (2022-2024)")));
        resume.setEducation(mapper.writeValueAsString(List.of("Universidade Federal - Bacharelado em Computação")));
        resume.setRawText("Experiência com desenvolvimento de aplicações web usando Java, Spring Boot, React, "
                + "SQL e banco de dados.");
        resume = resumes.save(resume);

        for (DemoJob spec : DEMO_JOBS) {
            Job job = new Job();
            job.setRecruiterId(recruiter.getId());
            job.setTitle(spec.title());
            job.setCompany(spec.company());
            job.setDescription(spec.description());
            job.setSkillsRequired(mapper.writeValueAsString(spec.skills()));
            job.setRequirements(mapper.writeValueAsString(spec.requirements()));
            job.setLocation(spec.location());
            job.setSalaryRange(spec.salaryRange());
            job = jobs.save(job);

            // Usa o mesmo motor de matching da aplicação, para os dados de demo serem coerentes.
            MatchResult result = AiMatcher.calculateCompatibility(
                    new ResumeData(resume.getSkills(), resume.getExperience(), resume.getEducation(), resume.getRawText()),
                    new JobData(job.getTitle(), job.getDescription(), job.getSkillsRequired(), job.getRequirements()));

            Application application = new Application();
            application.setJobId(job.getId());
            application.setResumeId(resume.getId());
            application.setCandidateId(candidate.getId());
            application.setCompatibilityScore(result.score());
            application.setStatus(ApplicationStatus.PENDING);
            applications.save(application);
            log.info("  ✅ {}: {}%", job.getTitle(), result.score());
        }
        log.info("🎉 Banco populado! Credenciais: recrutador / 123456 (recrutador) e adan / 123456 (candidato)");
    }

    private static User user(String username, String email, String fullName, String hash, UserType type) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(email);
        u.setFullName(fullName);
        u.setHashedPassword(hash);
        u.setUserType(type);
        return u;
    }
}
