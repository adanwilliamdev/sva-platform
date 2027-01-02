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
            new DemoJob("Desenvolvedor Backend Java Júnior", "TechNova Solutions",
                    "Atuação em APIs REST com Java e Spring Boot, persistência em PostgreSQL e entrega via Docker.",
                    List.of("Java", "Spring Boot", "PostgreSQL", "Docker", "Git"),
                    List.of("Conhecimento de orientação a objetos", "Noções de SQL e modelagem relacional"), "Remoto", "R$ 4.000 - R$ 6.000"),
            new DemoJob("Desenvolvedor Java Pleno", "FinCore", "Evolução de serviços de pagamentos em Java 21 com Spring Boot e mensageria.",
                    List.of("Java", "Spring Boot", "Kafka", "PostgreSQL", "Testes automatizados"),
                    List.of("3+ anos com Java", "Experiência com microsserviços"), "São Paulo", "R$ 9.000 - R$ 13.000"),
            new DemoJob("Desenvolvedor Java Full Stack", "TechNova Solutions",
                    "Vaga para desenvolvedor Java com Spring Boot e React",
                    List.of("Java", "Spring Boot", "React", "SQL"),
                    List.of("Experiência com Java 8+", "Conhecimento em Spring Boot"), "Remoto", "R$ 8.000 - R$ 12.000"),
            new DemoJob("Engenheiro de Software Backend", "Cloudwise", "Construção de APIs escaláveis, observabilidade e CI/CD.",
                    List.of("Java", "Docker", "AWS", "CI/CD", "SQL"),
                    List.of("Boas práticas de arquitetura", "Experiência com cloud"), "Belo Horizonte", "R$ 10.000 - R$ 15.000"),
            new DemoJob("Analista de Dados", "DataCorp", "Vaga para analista de dados com SQL e Python",
                    List.of("SQL", "Python", "Power BI"),
                    List.of("Experiência com SQL", "Conhecimento em Power BI"), "Remoto", "R$ 6.000 - R$ 9.000"),
            new DemoJob("Desenvolvedor Python Pleno", "DataLab", "Vaga para desenvolvedor Python com Django",
                    List.of("Python", "Django", "PostgreSQL"),
                    List.of("Experiência com Django", "Conhecimento em PostgreSQL"), "São Paulo", "R$ 7.000 - R$ 10.000"),
            new DemoJob("Desenvolvedor Frontend React", "PixelHub", "Interfaces acessíveis e performáticas com React e TypeScript.",
                    List.of("React", "TypeScript", "JavaScript", "CSS"),
                    List.of("Portfólio com projetos reais"), "Remoto", "R$ 6.500 - R$ 9.500"),
            new DemoJob("Analista de Suporte N2", "NetBridge", "Atendimento de incidentes, monitoramento de ativos e automação de rotinas.",
                    List.of("Linux", "Redes", "SQL", "Monitoramento"),
                    List.of("Vivência em suporte técnico"), "Pirapora - MG", "R$ 3.500 - R$ 5.000"),
            new DemoJob("DevOps Engineer", "Cloudwise", "Pipelines, containers e infraestrutura como código.",
                    List.of("Docker", "Kubernetes", "AWS", "Terraform", "CI/CD"),
                    List.of("Experiência com Kubernetes"), "Remoto", "R$ 11.000 - R$ 16.000"),
            new DemoJob("QA Automation", "FinCore", "Automação de testes de API e interface.",
                    List.of("Java", "Selenium", "Testes automatizados", "SQL"),
                    List.of("Experiência com automação"), "São Paulo", "R$ 6.000 - R$ 8.500"),
            new DemoJob("Desenvolvedor Mobile Flutter", "Appify", "Aplicativos multiplataforma com Flutter.",
                    List.of("Flutter", "Dart", "REST", "Git"),
                    List.of("Experiência com publicação nas lojas"), "Remoto", "R$ 7.000 - R$ 10.000"),
            new DemoJob("Arquiteto de Soluções Java", "Cloudwise", "Definição de arquitetura e mentoria técnica.",
                    List.of("Java", "Spring Boot", "Microsserviços", "AWS", "Kafka"),
                    List.of("7+ anos de experiência"), "Belo Horizonte", "R$ 16.000 - R$ 22.000"));

    private Seeder() {}

    public static void run(Store store) {
        if (store.userByUsername("recrutador").isPresent()) {
            LOG.info("⚠️ Banco já populado. Pulando seed...");
            return;
        }
        String hash = Passwords.hash("123456");
        User recruiter = store.insertUser("recrutador@teste.com", "recrutador", hash, "Recrutador Teste", Model.RECRUITER);
        store.trustUser(recruiter.id());
        User candidate = store.insertUser("adan@teste.com", "adan", hash, "Adan William", Model.CANDIDATE);
        store.trustUser(candidate.id());
        Resume resume = store.insertResume(candidate.id(), "Desenvolvedor Java",
                Lists.toJson(List.of("Java", "Spring Boot", "React", "SQL", "JavaScript", "Docker", "AWS")),
                Lists.toJson(List.of("Empresa XPTO - Desenvolvedor Java (2022-2024)")),
                Lists.toJson(List.of("Universidade Federal - Bacharelado em Computação")),
                "Experiência com desenvolvimento de aplicações web usando Java, Spring Boot, React, SQL e banco de dados.",
                null, null);
        int index = 0;
        for (DemoJob spec : JOBS) {
            Job job = store.insertJob(recruiter.id(), spec.title(), spec.company(), spec.description(),
                    Lists.toJson(spec.requirements()), Lists.toJson(spec.skills()), spec.location(), spec.salary());
            MatchResult result = AiMatcher.calculateCompatibility(
                    new ResumeData(resume.skills(), resume.experience(), resume.education(), resume.rawText()),
                    new JobData(job.title(), job.description(), job.skillsRequired(), job.requirements()));
            if (index++ < 5) { // o candidato de demonstração se candidata às 5 primeiras, com status variados
                Application application = store.insertApplication(job.id(), candidate.id(), resume.id(), result.score());
                if (index == 2) {
                    store.setApplicationStatus(application.id(), Model.PENDING, Model.REVIEWED);
                } else if (index == 5) {
                    store.setApplicationStatus(application.id(), Model.PENDING, Model.REJECTED);
                }
            }
            LOG.info("  ✅ " + job.title() + ": " + result.score() + "%");
        }
        LOG.info("🎉 Banco populado! Credenciais: recrutador / 123456 (recrutador) e adan / 123456 (candidato)");
    }
}
