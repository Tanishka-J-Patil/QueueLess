package com.queueless.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.queueless.entity.User;
import com.queueless.enums.Role;
import com.queueless.security.JwtService;
import com.queueless.security.JwtService.IssuedToken;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "test-secret-key-with-at-least-32-bytes-length";
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    @Test
    void rejectsSecretShorterThan32Bytes() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-29T03:00:00Z"), ZONE);
        assertThrows(IllegalStateException.class, () -> new JwtService("too-short", 60, clock));
    }

    @Test
    void generatesAndParsesClaims() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-29T03:00:00Z"), ZONE);
        JwtService jwtService = new JwtService(SECRET, 60, clock);
        User user = new User("Asha", "asha@example.com", "hash", Role.PATIENT, true, LocalDateTime.now(clock));

        IssuedToken issued = jwtService.generateToken(user);
        assertNotNull(issued.token());
        assertEquals(Instant.parse("2026-12-29T04:00:00Z"), issued.expiresAt());

        Claims claims = jwtService.parseClaims(issued.token());
        assertEquals("asha@example.com", claims.getSubject());
        assertEquals("PATIENT", claims.get("role", String.class));
    }

    @Test
    void rejectsTamperedToken() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-29T03:00:00Z"), ZONE);
        JwtService jwtService = new JwtService(SECRET, 60, clock);
        User user = new User("Asha", "asha@example.com", "hash", Role.DOCTOR, true, LocalDateTime.now(clock));

        String tampered = jwtService.generateToken(user).token() + "x";
        assertThrows(JwtException.class, () -> jwtService.parseClaims(tampered));
    }

    @Test
    void rejectsExpiredToken() {
        Instant issuedAt = Instant.parse("2026-12-29T03:00:00Z");
        JwtService issuer = new JwtService(SECRET, 30, Clock.fixed(issuedAt, ZONE));
        JwtService verifier = new JwtService(SECRET, 30, Clock.fixed(issuedAt.plusSeconds(31 * 60), ZONE));
        User user = new User("Asha", "asha@example.com", "hash", Role.ADMIN, true, LocalDateTime.now(Clock.fixed(issuedAt, ZONE)));

        String token = issuer.generateToken(user).token();
        assertThrows(ExpiredJwtException.class, () -> verifier.parseClaims(token));
    }
}
