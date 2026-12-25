package sva;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ConfigTest {

    @Test
    void publishedSecretIsNeverUsed() {
        String generated = Config.resolveSecret("development", Config.DEFAULT_SECRET);
        assertNotEquals(Config.DEFAULT_SECRET, generated);
        assertNotEquals(generated, Config.resolveSecret("development", ""));
        assertThrows(IllegalStateException.class, () -> Config.resolveSecret("production", ""));
        assertThrows(IllegalStateException.class, () -> Config.resolveSecret("production", Config.DEFAULT_SECRET));
        String own = "0123456789abcdef0123456789abcdef";
        assertEquals(own, Config.resolveSecret("production", own));
    }
}
