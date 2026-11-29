package com.gifttogether.auth.jwt;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtTokenProviderTest {
    private static final Instant ISSUED = Instant.parse("2026-01-01T00:00:00Z");
    private static final byte[] KEY = new byte[32];

    @Test
    void acceptsIssuedTokenUntilButNotAtExpiration() {
        String token = providerAt(ISSUED).createAccessToken(42L);
        assertEquals(42L, providerAt(ISSUED.plusMillis(999)).getUserId(token));
        assertThrows(JwtException.class, () -> providerAt(ISSUED.plusSeconds(1)).getUserId(token));
        assertThrows(JwtException.class, () -> providerAt(ISSUED.plusMillis(1001)).getUserId(token));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"abc", "0", "-1", "9223372036854775808"})
    void rejectsInvalidSubjects(String subject) {
        String token = Jwts.builder().subject(subject).expiration(Date.from(ISSUED.plusSeconds(1)))
                .signWith(Keys.hmacShaKeyFor(KEY)).compact();
        assertThrows(JwtException.class, () -> providerAt(ISSUED).getUserId(token));
    }

    @Test
    void requiresExpiration() {
        String token = Jwts.builder().subject("42").signWith(Keys.hmacShaKeyFor(KEY)).compact();
        assertThrows(JwtException.class, () -> providerAt(ISSUED).getUserId(token));
    }

    @Test
    void rejectsDifferentKeyUnsignedAndMalformedTokens() {
        byte[] differentKey = new byte[32];
        Arrays.fill(differentKey, (byte) 1);
        String wrongKey = Jwts.builder().subject("42").expiration(Date.from(ISSUED.plusSeconds(1)))
                .signWith(Keys.hmacShaKeyFor(differentKey)).compact();
        String unsigned = Jwts.builder().subject("42").expiration(Date.from(ISSUED.plusSeconds(1))).compact();
        JwtTokenProvider provider = providerAt(ISSUED);
        assertThrows(JwtException.class, () -> provider.getUserId(wrongKey));
        assertThrows(JwtException.class, () -> provider.getUserId(unsigned));
        assertThrows(JwtException.class, () -> provider.getUserId("malformed"));
    }

    @Test
    void rejectsChangedSignaturePayloadAndAlgorithm() {
        JwtTokenProvider provider = providerAt(ISSUED);
        String[] parts = provider.createAccessToken(42L).split("\\.");
        String changedSignature = (parts[2].startsWith("A") ? "B" : "A") + parts[2].substring(1);
        String changedPayload = base64Url("{\"sub\":\"43\",\"exp\":1767225601}");
        String unknownAlgorithm = base64Url("{\"alg\":\"unknown\"}");
        assertThrows(JwtException.class, () -> provider.getUserId(parts[0] + "." + parts[1] + "." + changedSignature));
        assertThrows(JwtException.class, () -> provider.getUserId(parts[0] + "." + changedPayload + "." + parts[2]));
        assertThrows(JwtException.class, () -> provider.getUserId(unknownAlgorithm + "." + parts[1] + "." + parts[2]));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"Basic abc", "Bearer", "Bearer ", "Bearer invalid"})
    void doesNotAuthenticateMalformedOrMissingAuthorization(String authorization) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        new JwtAuthenticationFilter(providerAt(ISSUED)).doFilter(
                request, new MockHttpServletResponse(),
                (req, res) -> assertNull(SecurityContextHolder.getContext().getAuthentication()));
    }

    @Test
    void clearsExistingContextOnInvalidBearerToken() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer invalid");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(42L, null));
        try {
            new JwtAuthenticationFilter(providerAt(ISSUED)).doFilter(
                    request, new MockHttpServletResponse(),
                    (req, res) -> assertNull(SecurityContextHolder.getContext().getAuthentication()));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private String base64Url(String json) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    private JwtTokenProvider providerAt(Instant now) {
        return new JwtTokenProvider(Base64.getEncoder().encodeToString(KEY), 1000,
                Clock.fixed(now, ZoneOffset.UTC));
    }
}
