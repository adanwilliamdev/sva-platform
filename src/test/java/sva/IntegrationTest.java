package sva;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import sva.db.Db;
import sva.db.Model;
import sva.db.Model.Application;
import sva.db.Model.Job;
import sva.db.Model.Resume;
import sva.db.Model.User;
import sva.db.Store;
import sva.security.Jwt;
import sva.service.*;

/**
 * Regras de negócio contra um PostgreSQL real. Usa Testcontainers (precisa de Docker); para usar um banco já
 * no ar, defina TEST_DB_URL, TEST_DB_USER e TEST_DB_PASSWORD (use um banco descartável).
 */
class IntegrationTest {
    private static PostgreSQLContainer<?> container;
    private static Db db;
    private static Store store;
    private static ApplicationService applications;
    private static InterviewService interviews;
    private static JobService jobs;
    private static ResumeService resumes;
    private static AccountService accounts;
    private static ChatService chat;
    private static AuthService auth;

    @BeforeAll
    static void start() {
        String url = System.getenv("TEST_DB_URL");
        if (url != null) {
            db = new Db(url, System.getenv("TEST_DB_USER"), System.getenv("TEST_DB_PASSWORD"), 5);
        } else {
            container = new PostgreSQLContainer<>("postgres:16-alpine");
            container.start();
            db = new Db(container.getJdbcUrl(), container.getUsername(), container.getPassword(), 5);
        }
        db.migrate();
        store = new Store(db);
        store.ensureSingleScheduledInterviewIndex();
        Config cfg = new Config("test", "0123456789abcdef0123456789abcdef", 30, 0, "", "", "", 1,
                Path.of("target/uploads"), 5, List.of(".pdf", ".docx"), new Config.Rate(100, 60),
                new Config.Rate(100, 60), false, "America/Sao_Paulo",
                new Config.Smtp("", 587, "", "", "x@y.z"), false,
                new Config.Security(java.util.Set.of(), new Config.Rate(100, 60), new Config.Rate(100, 60), 2));
        Notifier notifier = new Notifier(cfg);
        FileProcessor files = new FileProcessor(cfg);
        applications = new ApplicationService(store, notifier);
        interviews = new InterviewService(store, notifier);
        jobs = new JobService(store);
        resumes = new ResumeService(store, files, 2);
        accounts = new AccountService(store, files);
        chat = new ChatService(store);
        auth = new AuthService(store, new Jwt(cfg.secretKey(), 30));
    }

    @AfterAll
    static void stop() {
        if (db != null) {
            db.close();
        }
        if (container != null) {
            container.stop();
        }
    }

    private static User user(String type) {
        String id = UUID.randomUUID().toString().substring(0, 12);
        User created = auth.register(id + "@teste.com", id, "Pessoa " + id, "segredo123", type);
        store.trustUser(created.id());
        return store.userById(created.id()).orElseThrow();
    }

    private static Job job(User recruiter) {
        return jobs.create(recruiter, "Dev Java", "Empresa", "Descrição", "[]", "[\"Java\"]", "Remoto", null);
    }

    private static Resume resume(User candidate) {
        return resumes.create(candidate, "Currículo", "[\"Java\"]", "[]", "[]", null, null);
    }

    @Test
    void applicationFlowRespectsRulesAndPermissions() {
        User recruiter = user(Model.RECRUITER);
        User other = user(Model.RECRUITER);
        User candidate = user(Model.CANDIDATE);
        Job job = job(recruiter);
        Resume resume = resume(candidate);
        Application app = applications.apply(candidate, job.id(), resume.id());

        assertThrows(ApiException.class, () -> applications.apply(candidate, job.id(), resume.id()), "duplicada");
        assertThrows(ApiException.class, () -> applications.forJob(job.id(), other));
        assertThrows(ApiException.class, () -> applications.updateStatus(app.id(), "reviewed", other));
        assertThrows(ApiException.class, () -> resumes.get(resume.id(), other));
        assertNotNull(resumes.get(resume.id(), recruiter));
        assertThrows(ApiException.class, () -> resumes.delete(resume.id(), candidate), "em uso");

        applications.updateStatus(app.id(), "reviewed", recruiter);
        assertFalse(store.setApplicationStatus(app.id(), "pending", "rejected"), "status desatualizado");

        Instant when = Instant.now().plus(1, ChronoUnit.DAYS);
        interviews.schedule(recruiter, app.id(), when, "Sala 1", null);
        assertThrows(ApiException.class, () -> interviews.schedule(recruiter, app.id(), when, "Sala 2", null));
        assertThrows(ApiException.class, () -> applications.withdraw(app.id(), candidate));
    }

    @Test
    void recruiterDeletionKeepsCandidateHistory() {
        User recruiter = user(Model.RECRUITER);
        User candidate = user(Model.CANDIDATE);
        Job job = job(recruiter);
        Application app = applications.apply(candidate, job.id(), resume(candidate).id());
        applications.updateStatus(app.id(), "reviewed", recruiter);
        interviews.schedule(recruiter, app.id(), Instant.now().plus(1, ChronoUnit.DAYS), null, null);
        int conversation = chat.start(recruiter, job.id(), candidate.id());
        chat.send(conversation, recruiter, "Olá");

        assertThrows(ApiException.class, () -> accounts.delete(recruiter, "errada"));
        accounts.delete(recruiter, "segredo123");

        assertEquals(1, applications.mine(candidate).size());
        assertEquals("cancelled", interviews.mine(candidate).get(0).interview().status());
        assertEquals(1, chat.open(conversation, candidate, null).messages().size());
        assertThrows(ApiException.class, () -> chat.send(conversation, candidate, "Oi?"));
        assertFalse(store.job(job.id()).orElseThrow().active());
        User removed = store.userById(recruiter.id()).orElseThrow();
        assertEquals("Conta excluída", removed.fullName());
        assertFalse(removed.email().equals(recruiter.email()));
        assertThrows(ApiException.class, () -> auth.login(recruiter.username(), "segredo123"));
    }

    @Test
    void candidateDeletionRemovesData() {
        User recruiter = user(Model.RECRUITER);
        User candidate = user(Model.CANDIDATE);
        Job job = job(recruiter);
        applications.apply(candidate, job.id(), resume(candidate).id());
        accounts.delete(candidate, "segredo123");
        assertTrue(store.userById(candidate.id()).isEmpty());
        assertTrue(applications.forJob(job.id(), recruiter).isEmpty());
    }

    @Test
    void unverifiedAndUnapprovedAccountsAreBlocked() {
        String id = UUID.randomUUID().toString().substring(0, 12);
        User created = auth.register(id + "@teste.com", id, "Nova", "segredo123", Model.RECRUITER);
        assertThrows(AuthService.UnverifiedEmail.class, () -> auth.login(id, "segredo123"));
        assertFalse(store.approveRecruiter(created.id()), "não aprova sem e-mail confirmado");

        store.insertEmailVerification("t" + id, created.id(), Instant.now().plusSeconds(60));
        assertTrue(store.verifyEmail("t" + id));
        assertFalse(store.verifyEmail("t" + id), "uso único");
        assertThrows(ApiException.class, () -> job(store.userById(created.id()).orElseThrow()));

        assertTrue(store.approveRecruiter(created.id()));
        assertNotNull(job(store.userById(created.id()).orElseThrow()));
    }

    @Test
    void passwordResetIsAtomicAndSingleUse() {
        User user = user(Model.CANDIDATE);
        String token = UUID.randomUUID().toString();
        store.insertPasswordReset(token, user.id(), Instant.now().plusSeconds(60));
        assertThrows(Db.DbException.class, () -> store.resetPassword(token, "x".repeat(300)));
        assertTrue(store.resetPassword(token, "novo"), "o token sobrevive à falha");
        assertFalse(store.resetPassword(token, "outro"));
    }

    @Test
    void resumeQuotaAndTransactionRollback() {
        User candidate = user(Model.CANDIDATE);
        resume(candidate);
        resume(candidate);
        assertThrows(ApiException.class, () -> resume(candidate));
        assertThrows(IllegalStateException.class, () -> db.transaction(() -> {
            db.update("delete from resumes where user_id = ?", candidate.id());
            throw new IllegalStateException("desfaz");
        }));
        assertEquals(2, store.resumeCount(candidate.id()));
        assertEquals(2, store.resumesByIds(resumes.listMine(candidate).stream().map(Resume::id).toList()).size());
    }

    @Test
    void messagesArePaginated() {
        User recruiter = user(Model.RECRUITER);
        User candidate = user(Model.CANDIDATE);
        Job job = job(recruiter);
        applications.apply(candidate, job.id(), resume(candidate).id());
        int conversation = chat.start(recruiter, job.id(), candidate.id());
        for (int i = 0; i < ChatService.PAGE_SIZE + 3; i++) {
            chat.send(conversation, recruiter, "m" + i);
        }
        ChatService.Slice latest = chat.open(conversation, candidate, null);
        assertEquals(ChatService.PAGE_SIZE, latest.messages().size());
        assertEquals("m3", latest.messages().get(0).message());
        ChatService.Slice older = chat.open(conversation, candidate, latest.olderThan());
        assertEquals(3, older.messages().size());
        assertEquals(0, older.olderThan());
    }

    @Test
    void searchRanksByCompatibilityAndFiltersSalary() {
        User recruiter = user(Model.RECRUITER);
        User candidate = user(Model.CANDIDATE);
        String tag = "busca" + candidate.id();
        jobs.create(recruiter, tag + " A", "E", "d", "[]", "[\"Cobol\"]", null, "R$ 3 mil");
        jobs.create(recruiter, tag + " B", "E", "d", "[]", "[\"Java\"]", null, "R$ 9 mil");
        List<Resume> mine = List.of(resume(candidate));
        assertTrue(jobs.search(tag, "", 1, null, mine).items().get(0).title().endsWith("B"));
        assertEquals(1, jobs.search(tag, "", 1, 5000, List.of()).total());
    }
}
