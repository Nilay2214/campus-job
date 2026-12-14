package com.placement.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

@Component
public class JwtUtil {

    @Value("${app.jwt.secret}")
    private String secret;

    @Value("${app.jwt.expiration-ms}")
    private long jwtExpirationMs;

    public String generateToken(UserDetails userDetails) {
        Map<String, Object> claims = new HashMap<>();
        if (userDetails instanceof AppUserDetails appUserDetails) {
            claims.put("tokenVersion", appUserDetails.getTokenVersion());
        }
        return createToken(claims, userDetails.getUsername());
    }

    public Integer extractTokenVersion(String token) {
        try {
            Object value = extractClaim(token, claims -> claims.get("tokenVersion"));
            if (value instanceof Number number) return number.intValue();
            return null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public String generateOnboardingToken(String email, Long userId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("purpose", "phone-onboarding");
        claims.put("uid", userId);
        return Jwts.builder()
                .claims(claims)
                .subject(email)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 10 * 60 * 1000L))
                .signWith(getSigningKey())
                .compact();
    }

    public boolean validateOnboardingToken(String token, String email) {
        try {
            Claims claims = extractAllClaims(token);
            return "phone-onboarding".equals(claims.get("purpose", String.class))
                    && email.equalsIgnoreCase(claims.getSubject())
                    && claims.get("uid") instanceof Number
                    && !isTokenExpired(token);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public Long extractOnboardingUserId(String token) {
        try {
            Claims claims = extractAllClaims(token);
            Object uid = claims.get("uid");
            if (uid instanceof Number number) return number.longValue();
            if (uid instanceof String value) return Long.parseLong(value);
            return null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private String createToken(Map<String, Object> claims, String subject) {
        return Jwts.builder()
                .claims(claims)
                .subject(subject)
                .issuedAt(new Date(System.currentTimeMillis()))
                .expiration(new Date(System.currentTimeMillis() + jwtExpirationMs))
                .signWith(getSigningKey())
                .compact();
    }

    public Boolean validateToken(String token, UserDetails userDetails) {
        try {
            Claims claims = extractAllClaims(token);
            Object purpose = claims.get("purpose");
            if (purpose != null) return false;
            if (!(userDetails instanceof AppUserDetails appUserDetails)) return false;
            Object tokenVersion = claims.get("tokenVersion");
            if (!(tokenVersion instanceof Number version)
                    || version.intValue() != appUserDetails.getTokenVersion()
                    || !appUserDetails.isEnabled()) {
                return false;
            }
            final String username = claims.getSubject();
            return (username.equals(userDetails.getUsername()) && !isTokenExpired(token));
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private Boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    private Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    private SecretKey getSigningKey() {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
