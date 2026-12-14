package com.placement.config;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilOnboardingTokenTest {

    private static final String SECRET = "test-only-insecure-secret-not-for-production-0000000000";
    private JwtUtil jwtUtil;
    private SecretKey signingKey;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", SECRET);
        ReflectionTestUtils.setField(jwtUtil, "jwtExpirationMs", 86_400_000L);
        signingKey = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void onboardingTokenIsPurposeBoundAndExpiresAfterTenMinutes() {
        long issuedAt = System.currentTimeMillis();
        String token = jwtUtil.generateOnboardingToken("verified@example.com", 42L);
        Date expiry = jwtUtil.extractClaim(token, claims -> claims.getExpiration());

        assertTrue(jwtUtil.validateOnboardingToken(token, "verified@example.com"));
        assertEquals(42L, jwtUtil.extractOnboardingUserId(token));
        assertEquals("verified@example.com", jwtUtil.extractUsername(token));
        assertTrue(expiry.getTime() >= issuedAt + 599_000L);
        assertTrue(expiry.getTime() <= issuedAt + 601_000L);
        assertFalse(jwtUtil.validateOnboardingToken(token, "another@example.com"));
        assertFalse(jwtUtil.validateToken(token, User.withUsername("verified@example.com")
                .password("unused").roles("STUDENT").build()));
    }

    @Test
    void normalExpiredTamperedAndWrongPurposeTokensAreNotOnboardingTokens() {
        String normalToken = Jwts.builder().subject("verified@example.com")
                .issuedAt(new Date()).expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(signingKey).compact();
        String expiredToken = signedToken("verified@example.com", Map.of(
                "purpose", "phone-onboarding", "uid", 42L),
                new Date(System.currentTimeMillis() - 60_000L));
        String wrongPurposeToken = signedToken("verified@example.com", Map.of(
                "purpose", "access", "uid", 42L),
                new Date(System.currentTimeMillis() + 60_000L));
        String tamperedToken = normalToken.substring(0, normalToken.length() - 1)
                + (normalToken.endsWith("a") ? "b" : "a");

        assertFalse(jwtUtil.validateOnboardingToken(normalToken, "verified@example.com"));
        assertFalse(jwtUtil.validateOnboardingToken(expiredToken, "verified@example.com"));
        assertFalse(jwtUtil.validateOnboardingToken(wrongPurposeToken, "verified@example.com"));
        assertFalse(jwtUtil.validateOnboardingToken(tamperedToken, "verified@example.com"));
        assertFalse(jwtUtil.validateOnboardingToken("not-a-jwt", "verified@example.com"));
    }

    private String signedToken(String subject, Map<String, Object> claims, Date expiry) {
        return Jwts.builder().claims(claims).subject(subject)
                .issuedAt(new Date(System.currentTimeMillis() - 120_000L))
                .expiration(expiry).signWith(signingKey).compact();
    }
}
