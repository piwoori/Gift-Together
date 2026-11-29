
package com.gifttogether.auth.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

@Component
public class JwtTokenProvider {

    private final SecretKey secretKey;
    private final long accessTokenExpirationMs;
    private final Clock clock;

    @Autowired
    public JwtTokenProvider(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.access-token-expiration-ms}") long expirationMs
    ) {
        this(secret, expirationMs, Clock.systemUTC());
    }

    JwtTokenProvider(String secret, long expirationMs, Clock clock) {
        byte[] keyBytes = Base64.getDecoder().decode(secret);

        if (keyBytes.length < 32) {
            throw new IllegalArgumentException(
                    "JWT secret must be at least 32 bytes"
            );
        }

        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
        this.accessTokenExpirationMs = expirationMs;
        this.clock = clock;
    }

    public String createAccessToken(Long userId) {
        Instant now = clock.instant();

        return Jwts.builder()
                .subject(userId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(
                        now.plusMillis(accessTokenExpirationMs)
                ))
                .signWith(secretKey)
                .compact();
    }

    public Long getUserId(String token) {
        Instant now = clock.instant();
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .clock(() -> Date.from(now))
                .build()
                .parseSignedClaims(token)
                .getPayload();

        Date expiration = claims.getExpiration();
        if (expiration == null || !expiration.toInstant().isAfter(now)) {
            throw new JwtException("JWT has no valid expiration");
        }

        String subject = claims.getSubject();

        if (subject == null) {
            throw new JwtException("JWT subject is missing");
        }

        try {
            long userId = Long.parseLong(subject);
            if (userId <= 0) {
                throw new JwtException("Invalid JWT subject");
            }
            return userId;
        } catch (NumberFormatException e) {
            throw new JwtException("Invalid JWT subject", e);
        }
    }
}
