package sva;

import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Logger;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.support.GenericApplicationContext;
import sva.db.Db;
import sva.db.Store;
import sva.service.Seeder;
import sva.view.Format;

/** Ponto de entrada: prepara o banco e sobe a aplicação Spring Boot. */
@SpringBootApplication
public class Main {
    private static final Logger LOG = Logger.getLogger(Main.class.getName());

    public static void main(String[] args) throws Exception {
        Config cfg = Config.fromEnv();
        Files.createDirectories(cfg.uploadDir().resolve("resumes"));

        Db db = new Db(cfg.dbUrl(), cfg.dbUser(), cfg.dbPassword(), cfg.dbPoolSize());
        db.migrate();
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
        application(cfg, db).run(args);
    }

    /** Monta a aplicação sem tocar no banco (os testes usam um {@link Db} próprio). */
    public static SpringApplication application(Config cfg, Db db) {
        Format.zone(cfg.notificationTz());
        SpringApplication app = new SpringApplication(Main.class);
        app.setDefaultProperties(properties(cfg));
        app.addInitializers((ApplicationContextInitializer<GenericApplicationContext>) context -> {
            context.registerBean(Config.class, () -> cfg);
            context.registerBean(Db.class, () -> db, definition -> definition.setDestroyMethodName("close"));
        });
        return app;
    }

    private static Map<String, Object> properties(Config cfg) {
        Map<String, Object> p = new HashMap<>();
        p.put("server.port", cfg.port());
        p.put("spring.threads.virtual.enabled", true);
        p.put("spring.mvc.static-path-pattern", "/static/**");
        p.put("spring.web.resources.cache.period", "3600s");
        // folga para os demais campos; o limite exato do arquivo é conferido pelo serviço
        p.put("spring.servlet.multipart.max-file-size", (cfg.maxUploadMb() + 1) + "MB");
        p.put("spring.servlet.multipart.max-request-size", (cfg.maxUploadMb() + 2) + "MB");
        p.put("server.tomcat.max-swallow-size", "20MB");
        p.put("server.servlet.session.timeout", cfg.tokenMinutes() + "m");
        p.put("server.servlet.session.tracking-modes", "cookie");
        p.put("server.servlet.session.cookie.name", "sva_session");
        p.put("server.servlet.session.cookie.http-only", true);
        p.put("server.servlet.session.cookie.same-site", "lax");
        p.put("server.servlet.session.cookie.secure", cfg.production());
        if (Boolean.parseBoolean(System.getenv().getOrDefault("TRUST_PROXY", "false"))) {
            p.put("server.forward-headers-strategy", "native");
        }
        return p;
    }
}
