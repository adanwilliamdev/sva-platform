package sva.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SecurityTest {
    @Test
    void passwordRoundTrip() {
        String hash = Passwords.hash("segredo123");
        assertTrue(Passwords.matches("segredo123", hash));
        assertFalse(Passwords.matches("outra", hash));
        assertFalse(Passwords.matches("x", "lixo"));
    }
}
