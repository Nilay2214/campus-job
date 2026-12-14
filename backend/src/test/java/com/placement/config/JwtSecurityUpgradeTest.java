package com.placement.config;

import com.placement.entity.User;
import com.placement.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtSecurityUpgradeTest {

    private static final String TEST_SECRET = "test-only-insecure-secret-not-for-production-0000000000";

    private JwtUtil jwtUtil;
    private CustomUserDetailsService userDetailsService;
    private JwtAuthenticationFilter filter;

    @Mock
    private UserRepository userRepository;

    @Mock
    private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", TEST_SECRET);
        ReflectionTestUtils.setField(jwtUtil, "jwtExpirationMs", 86400000L);

        userDetailsService = new CustomUserDetailsService(userRepository);
        filter = new JwtAuthenticationFilter(jwtUtil, userDetailsService);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void generateToken_embedsCurrentTokenVersion_andValidatesEnabledUser() throws Exception {
        User user = User.builder()
                .email("student@example.com")
                .password("encoded")
                .role(User.Role.STUDENT)
                .enabled(true)
                .tokenVersion(3)
                .build();
        AppUserDetails details = AppUserDetails.from(user);
        String token = jwtUtil.generateToken(details);

        assertEquals(3, jwtUtil.extractTokenVersion(token));
        assertTrue(jwtUtil.validateToken(token, details));

        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilterInternal(req, res, filterChain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals("student@example.com", SecurityContextHolder.getContext().getAuthentication().getName());
        verify(filterChain).doFilter(req, res);
    }

    @Test
    void filterAllowsOnlyTheRestrictedOnboardingEndpointsToValidateTheirOwnJwtPurpose() {
        MockHttpServletRequest onboardingRequest = new MockHttpServletRequest(
                "POST", "/api/auth/onboarding/mobile");
        MockHttpServletRequest verificationRequest = new MockHttpServletRequest(
                "POST", "/api/auth/onboarding/mobile/verify-otp");
        MockHttpServletRequest profileRequest = new MockHttpServletRequest(
                "GET", "/api/students/profile");

        assertTrue(filter.shouldNotFilter(onboardingRequest));
        assertTrue(filter.shouldNotFilter(verificationRequest));
        assertFalse(filter.shouldNotFilter(profileRequest));
    }

    @Test
    void filter_rejectsDisabledUserEvenWithMatchingTokenVersion() throws Exception {
        User activeUser = User.builder()
                .email("disabled@example.com")
                .password("encoded")
                .role(User.Role.STUDENT)
                .enabled(true)
                .tokenVersion(1)
                .build();
        String token = jwtUtil.generateToken(AppUserDetails.from(activeUser));

        User disabledUser = User.builder()
                .email("disabled@example.com")
                .password("encoded")
                .role(User.Role.STUDENT)
                .enabled(false)
                .tokenVersion(1)
                .build();
        when(userRepository.findByEmail("disabled@example.com")).thenReturn(Optional.of(disabledUser));

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilterInternal(req, res, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(401, res.getStatus());
        verifyNoInteractions(filterChain);
    }

    @Test
    void filter_rejectsOutdatedTokenVersion() throws Exception {
        User oldUser = User.builder()
                .email("user@example.com")
                .password("encoded")
                .role(User.Role.RECRUITER)
                .enabled(true)
                .tokenVersion(1)
                .build();
        String oldToken = jwtUtil.generateToken(AppUserDetails.from(oldUser));

        User updatedUser = User.builder()
                .email("user@example.com")
                .password("encoded")
                .role(User.Role.RECRUITER)
                .enabled(true)
                .tokenVersion(2)
                .build();
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(updatedUser));

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + oldToken);
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilterInternal(req, res, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(401, res.getStatus());
        verifyNoInteractions(filterChain);
    }

    @Test
    void filter_rejectsTokenWithoutTokenVersionClaim() throws Exception {
        String legacyToken = Jwts.builder()
                .subject("legacy@example.com")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60000))
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertNull(jwtUtil.extractTokenVersion(legacyToken));

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + legacyToken);
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilterInternal(req, res, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(401, res.getStatus());
        verifyNoInteractions(userRepository);
        verifyNoInteractions(filterChain);
    }
}
