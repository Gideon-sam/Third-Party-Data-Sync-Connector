package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.util.Date;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "our-secret-only-for-tests-1234567890";

    private final JwtService jwtService = new JwtService(SECRET);

    @Test
    void goodTokenGivesTheUsername() {
        // given
        String token = jwtService.createToken("ravi");

        // when
        String username = jwtService.getUsername(token);

        // then
        assertEquals("ravi", username);
    }

    @Test
    void expiredTokenIsRefused() {
        // given: a token that ended 1 second ago
        String token = Jwts.builder()
                .subject("ravi")
                .expiration(new Date(System.currentTimeMillis() - 1000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes()))
                .compact();

        // when, then
        assertThrows(JwtException.class, () -> jwtService.getUsername(token));
    }

    @Test
    void tokenMadeWithAnotherSecretIsRefused() {
        // given
        JwtService otherServer = new JwtService("a-different-secret-for-tests-1234567890");
        String token = otherServer.createToken("ravi");

        // when, then
        assertThrows(JwtException.class, () -> jwtService.getUsername(token));
    }

    @Test
    void textThatIsNotATokenIsRefused() {
        // given
        String token = "hello";

        // when, then
        assertThrows(JwtException.class, () -> jwtService.getUsername(token));
    }
}
