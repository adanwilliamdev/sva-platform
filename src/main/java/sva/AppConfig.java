package sva;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import sva.db.Db;
import sva.db.Store;
import sva.service.*;

/** Beans dos serviços (que continuam sem anotações do Spring). */
@Configuration
public class AppConfig {
    @Bean
    Store store(Db db) { return new Store(db); }

    @Bean
    Notifier notifier(Config cfg) { return new Notifier(cfg); }

    @Bean
    FileProcessor fileProcessor(Config cfg) { return new FileProcessor(cfg); }

    @Bean
    AuthService authService(Store store) { return new AuthService(store); }

    @Bean
    JobService jobService(Store store) { return new JobService(store); }

    @Bean
    ResumeService resumeService(Store store, FileProcessor files, Config cfg) {
        return new ResumeService(store, files, cfg.security().maxResumesPerUser());
    }

    @Bean
    ApplicationService applicationService(Store store, Notifier notifier) {
        return new ApplicationService(store, notifier);
    }

    @Bean
    InterviewService interviewService(Store store, Notifier notifier) {
        return new InterviewService(store, notifier);
    }

    @Bean
    ChatService chatService(Store store) { return new ChatService(store); }

    @Bean
    AnalyticsService analyticsService(Store store) { return new AnalyticsService(store); }

    @Bean
    MatchService matchService(Store store) { return new MatchService(store); }

    @Bean
    AccountService accountService(Store store, FileProcessor files) { return new AccountService(store, files); }
}
