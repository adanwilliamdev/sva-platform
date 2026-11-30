package com.sva;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sva.config.RateLimit;
import com.sva.service.NotificationService;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ConfigTest {

    @Test
    void parsesRateLimit() {
        RateLimit r = RateLimit.parse("5/minute");
        assertEquals(5, r.limit());
        assertEquals(60, r.windowSeconds());
        assertEquals("5 per 1 minute", r.description());
        assertEquals(86_400, RateLimit.parse(" 10 / days ").windowSeconds());
        assertThrows(IllegalArgumentException.class, () -> RateLimit.parse("abc"));
    }

    @Test
    void formatsInterviewDateInConfiguredZone() {
        assertEquals("01/09/2026 11:00",
                NotificationService.formatInterviewDate(Instant.parse("2026-09-01T14:00:00Z"), "America/Sao_Paulo"));
    }
}
