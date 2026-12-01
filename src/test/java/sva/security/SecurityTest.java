package sva.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SecurityTest {
    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void passwordRoundTrip() {
        String hash = Passwords.hash("segredo123");
        assertTrue(Passwords.matches("segredo123", hash));
        assertFalse(Passwords.matches("outra", hash));
        assertFalse(Passwords.matches("x", "lixo"));
    }

    @Test
    void sessionRenewalOnlyAfterHalfLife() {
        Jwt jwt = new Jwt(SECRET, 30);
        Jwt.Claims fresh = jwt.claims(jwt.create("ana")).orElseThrow();
        assertFalse(jwt.stale(fresh));
        long twentyMinAgo = java.time.Instant.now().getEpochSecond() - 20 * 60;
        // token com 20 min de vida (mais da metade de 30): deve renovar, e ainda é válido
        Jwt.Claims old = jwt.claims(jwt.createAt("ana", twentyMinAgo)).orElseThrow();
        assertTrue(jwt.stale(old));
        assertEquals("ana", old.subject());
        // fora da janela (31 min) o token já expirou
        assertTrue(jwt.claims(jwt.createAt("ana", twentyMinAgo - 11 * 60)).isEmpty());
    }

    @Test
    void jwtRoundTripAndTamper() {
        Jwt jwt = new Jwt(SECRET, 30);
        String token = jwt.create("maria \"quote\"");
        assertEquals("maria \"quote\"", jwt.verify(token).orElseThrow());
        String[] p = token.split("\\.");
        assertTrue(jwt.verify(p[0] + "." + p[1] + "." + "AAAA").isEmpty());
        assertTrue(new Jwt("ffffffffffffffffffffffffffffffff", 30).verify(token).isEmpty());
        assertTrue(new Jwt(SECRET, -1).verify(new Jwt(SECRET, -1).create("x")).isEmpty()); // expirado
        assertTrue(jwt.verify(null).isEmpty());
        assertTrue(jwt.verify("a.b").isEmpty());
    }
}
