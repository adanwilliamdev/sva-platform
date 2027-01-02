package sva.web;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import sva.Config.Rate;

/** Rate limit por IP em janela fixa, em memória (substitui o contador Redis; vale por instância). */
public final class RateLimiter {
    private record Window(long resetAtMillis, int count) {}

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private volatile long lastSweep = System.currentTimeMillis();

    /** Segundos até poder tentar de novo, ou 0 se a requisição é permitida. */
    public long check(String scope, String ip, Rate rate) {
        long now = System.currentTimeMillis();
        sweep(now);
        String key = scope + ":" + ip;
        Window w = windows.compute(key, (k, old) -> old == null || old.resetAtMillis() <= now
                ? new Window(now + rate.windowSeconds() * 1000L, 1)
                : new Window(old.resetAtMillis(), old.count() + 1));
        if (w.count() <= rate.limit()) {
            return 0;
        }
        return Math.max(1, (w.resetAtMillis() - now + 999) / 1000);
    }

    public void reset(String scope, String key) {
        windows.remove(scope + ":" + key);
    }

    private void sweep(long now) {
        if (now - lastSweep < 60_000) {
            return;
        }
        lastSweep = now;
        windows.entrySet().removeIf(e -> e.getValue().resetAtMillis() <= now);
    }
}
