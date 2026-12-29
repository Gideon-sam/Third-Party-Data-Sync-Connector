package com.growfin.datasync.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Creates a token at login, and checks it on every later request. */
@Service
public class JwtService {

    private static final long EIGHT_HOURS = 8 * 60 * 60 * 1000;

    private final SecretKey key;

    // This converts your secret string into a cryptographic key that the JWT
    // library can use.
    public JwtService(@Value("${security.jwt-secret}") String secret) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes());
    }

    public String createToken(String username) {
        return Jwts.builder()
                .subject(username)
                .expiration(new Date(System.currentTimeMillis() + EIGHT_HOURS))
                .signWith(key)
                .compact();
    }

    /** Throws a JwtException if the token is expired, changed or not ours. */
    // this verifies the authrnticity of token i =n all request after creation
    public String getUsername(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
    }
}
