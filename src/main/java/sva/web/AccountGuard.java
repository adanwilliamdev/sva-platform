package sva.web;

import java.util.Locale;
import org.springframework.stereotype.Component;
import sva.Config;

/** Limite de tentativas de senha por conta, independentemente do IP. */
@Component
public class AccountGuard {
    private final RateLimiter limiter = new RateLimiter();
    private final Config cfg;

    public AccountGuard(Config cfg) {
        this.cfg = cfg;
    }

    /** Segundos de espera, ou 0 se a tentativa é permitida. */
    public long attempt(String username) {
        return limiter.check("account", key(username), cfg.security().accountLimit());
    }

    public void succeeded(String username) {
        limiter.reset("account", key(username));
    }

    private static String key(String username) {
        String key = username.strip().toLowerCase(Locale.ROOT);
        return key.substring(0, Math.min(key.length(), 64));
    }
}
