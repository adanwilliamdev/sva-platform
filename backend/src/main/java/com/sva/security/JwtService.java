package com.sva.security;

import com.sva.config.SvaProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

/** Emissão e validação de tokens JWT (HS256). O {@code sub} é o username. */
@Service
public class JwtService {

    private final SecretKey key;
    private final int expireMinutes;

    public JwtService(SvaProperties props) {
        this.key = Keys.hmacShaKeyFor(props.secretKey().getBytes(StandardCharsets.UTF_8));
        this.expireMinutes = props.accessTokenExpireMinutes();
    }

    public String createAccessToken(String subject) {
        return createAccessToken(subject, expireMinutes);
    }

    public String createAccessToken(String subject, int minutes) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(subject)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(minutes * 60L)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /** Claims do token, ou vazio se ele for inválido/expirado/forjado. */
    public Optional<Claims> decode(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            return claims.getSubject() == null ? Optional.empty() : Optional.of(claims);
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
