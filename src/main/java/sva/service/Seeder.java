package sva.service;

import java.util.List;
import java.util.logging.Logger;
import sva.db.Model;
import sva.db.Model.*;
import sva.db.Store;
import sva.matcher.AiMatcher;
import sva.matcher.AiMatcher.JobData;
import sva.matcher.AiMatcher.MatchResult;
import sva.matcher.AiMatcher.ResumeData;
import sva.security.Passwords;

/** Dados de demonstração (RUN_SEED=true). */
public final class Seeder {
    private static final Logger LOG = Logger.getLogger(Seeder.class.getName());

    private record DemoJob(String title, String company, String description, List<String> skills,
                           List<String> requirements, String location, String salary) {}

    private static final List<DemoJob> JOBS = List.of(
            new DemoJob("Desenvolvedor Java Full Stack", "TechNova Solutions",
                    "Vaga para desenvolvedor Java com Spring Boot e React",
                    List.of("Java", "Spring Boot", "React", "SQL"),
                    List.of("Experiência com Java 8+", "Conhecimento em Spring Boot"), "Remoto", "R$ 8.000 - R$ 12.000"),
            new DemoJob("Desenvolvedor Python Pleno", "DataLab", "Vaga para desenvolvedor Python com Django",
                    List.of("Python", "Django", "PostgreSQL"),
                    List.of("Experiência com Django", "Conhecimento em PostgreSQL"), "São Paulo", "R$ 7.000 - R$ 10.000"),
            new DemoJob("Analista de Dados", "DataCorp", "Vaga para analista de dados com SQL e Python",
                    List.of("SQL", "Python", "Power BI"),
                    List.of("Experiência com SQL", "Conhecimento em Power BI"), "Remoto", "R$ 6.000 - R$ 9.000"));

    private Seeder() {}

    public static void run(Store store) {
        if (store.userByUsername("recrutador").isPresent()) {
            LOG.info("⚠️ Banco já populado. Pulando seed...");
            return;
        }
        String hash = Passwords.hash("123456");
        User recruiter = store.insertUser("recrutador@teste.com", "recrutador", hash, "Recrutador Teste", Model.RECRUITER);
        User candidate = store.insertUser("adan@teste.com", "adan", hash, "Adan William", Model.CANDIDATE);
        Resume resume = store.insertResume(candidate.id(), "Desenvolvedor Java",
                Lists.toJson(List.of("Java", "Spring Boot", "React", "SQL", "JavaScript", "Docker", "AWS")),
                Lists.toJson(List.of("Empresa XPTO - Desenvolvedor Java (2022-2024)")),
                Lists.toJson(List.of("Universidade Federal - Bacharelado em Computação")),
                "Experiência com desenvolvimento de aplicações web usando Java, Spring Boot, React, SQL e banco de dados.",
                null, null);
        for (DemoJob spec : JOBS) {
            Job job = store.insertJob(recruiter.id(), spec.title(), spec.company(), spec.description(),
                    Lists.toJson(spec.requirements()), Lists.toJson(spec.skills()), spec.location(), spec.salary());
            MatchResult result = AiMatcher.calculateCompatibility(
                    new ResumeData(resume.skills(), resume.experience(), resume.education(), resume.rawText()),
                    new JobData(job.title(), job.description(), job.skillsRequired(), job.requirements()));
            store.insertApplication(job.id(), candidate.id(), resume.id(), result.score());
            LOG.info("  ✅ " + job.title() + ": " + result.score() + "%");
        }
        LOG.info("🎉 Banco populado! Credenciais: recrutador / 123456 (recrutador) e adan / 123456 (candidato)");
    }
}
