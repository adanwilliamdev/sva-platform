package sva;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.logging.Level;
import java.util.logging.Logger;
import sva.db.Db;
import sva.db.Store;
import sva.security.Jwt;
import sva.service.*;
import sva.view.Format;
import sva.web.App;
import sva.web.Server;

/** Ponto de entrada: monta as dependências manualmente (sem framework) e sobe o servidor. */
public final class Main {
    private static final Logger LOG = Logger.getLogger(Main.class.getName());

    private Main() {}

    public static void main(String[] args) throws Exception {
        Config cfg = Config.fromEnv();
        Format.zone(cfg.notificationTz());
        Files.createDirectories(cfg.uploadDir().resolve("resumes"));

        Db db = new Db(cfg.dbUrl(), cfg.dbUser(), cfg.dbPassword(), cfg.dbPoolSize());
        try (var in = Main.class.getResourceAsStream("/schema.sql")) {
            db.executeScript(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        Store store = new Store(db);
        try {
            store.ensureSingleScheduledInterviewIndex();
        } catch (RuntimeException e) {
            if (!Db.isIntegrityViolation(e)) {
                throw e;
            }
            LOG.warning("Há candidaturas com mais de uma entrevista agendada. Cancele as duplicadas e reinicie "
                    + "para ativar a proteção no banco.");
        }
        if (cfg.runSeed()) {
            Seeder.run(store);
        }

        Jwt jwt = new Jwt(cfg.secretKey(), cfg.tokenMinutes());
        Notifier notifier = new Notifier(cfg);
        AuthService auth = new AuthService(store, jwt);
        ChatService chatService = new ChatService(store);
        App app = new App(cfg, store, auth, new JobService(store),
                new ResumeService(store, new FileProcessor(cfg)), new ApplicationService(store, notifier),
                new InterviewService(store, notifier), chatService, new AnalyticsService(store), new MatchService(store));

        Server server = new Server(cfg, auth, app.routes()).unread(chatService::unread);
        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LOG.log(Level.INFO, "Encerrando…");
            server.stop();
            db.close();
        }));
    }
}
