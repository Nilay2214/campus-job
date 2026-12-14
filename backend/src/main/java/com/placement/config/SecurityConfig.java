
package com.placement.config;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final CustomUserDetailsService customUserDetailsService;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            CustomUserDetailsService customUserDetailsService) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.customUserDetailsService = customUserDetailsService;
    }

    // Configured strictly via environment-specific properties; never trust wildcard origins in prod.
    @Value("${app.cors.allowed-origins:}")
    private String corsAllowedOrigins;

    @Value("${app.cors.allowed-origin-patterns:}")
    private String corsAllowedOriginPatterns;

    @Value("${app.cors.allow-credentials:false}")
    private boolean corsAllowCredentials;

    @Value("${app.swagger.public:true}")
    private boolean swaggerPublic;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http)
            throws Exception {

        http
            .csrf(AbstractHttpConfigurer::disable)

            .cors(cors ->
                cors.configurationSource(corsConfigurationSource())
            )

            .headers(headers -> {
                headers.contentTypeOptions(Customizer.withDefaults());
                headers.frameOptions(frame -> frame.deny());
                headers.referrerPolicy(referrer -> referrer
                    .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN));
                headers.permissionsPolicy(permissions -> permissions
                    .policy("geolocation=(), microphone=(), camera=(), payment=()"));
                headers.contentSecurityPolicy(csp -> csp
                    .policyDirectives(buildCspDirectives()));
                headers.httpStrictTransportSecurity(hsts -> hsts
                    .includeSubDomains(true)
                    .maxAgeInSeconds(31536000));
            })

            .authorizeHttpRequests(auth -> {

                // Browser preflight requests must be processed by CORS.
                auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();

                // Public authentication and liveness/readiness health endpoints.
                auth.requestMatchers(
                    "/api/auth/register",
                    "/api/auth/login",
                    "/api/auth/firebase",
                    "/api/auth/google",
                    "/api/auth/mobile/request-otp",
                    "/api/auth/mobile/verify-otp",
                    "/api/auth/forgot-password",
                    "/api/auth/reset-password",
                    "/api/auth/verify-email",
                    "/api/auth/resend-verification",
                    "/api/auth/onboarding/mobile",
                    "/api/auth/onboarding/mobile/verify-otp",
                    "/api/public/**",
                    "/error",
                    "/actuator/health",
                    "/actuator/health/**"
                ).permitAll();

                // Protect all other Actuator endpoints (metrics, env, configprops, heapdump, etc.).
                auth.requestMatchers("/actuator/**").hasRole("ADMIN");

                // Swagger/OpenAPI is disabled in prod; permit public UI only in dev when configured.
                if (swaggerPublic) {
                    auth.requestMatchers(
                        "/swagger-ui.html",
                        "/swagger-ui/**",
                        "/v3/api-docs/**",
                        "/api-docs/**"
                    ).permitAll();
                } else {
                    auth.requestMatchers(
                        "/swagger-ui.html",
                        "/swagger-ui/**",
                        "/v3/api-docs/**",
                        "/api-docs/**"
                    ).hasRole("ADMIN");
                }

                // Resume files require controlled access through
                // the application's dedicated resume access endpoint.
                auth.requestMatchers("/uploads/**").denyAll();

                // Role-based authorization (aligned with controller @PreAuthorize rules).
                auth.requestMatchers("/api/admin/**")
                    .hasRole("ADMIN");

                auth.requestMatchers("/api/recruiters/companies/**")
                    .hasAnyRole("RECRUITER", "ADMIN");

                auth.requestMatchers("/api/recruiters/**")
                    .hasRole("RECRUITER");

                auth.requestMatchers("/api/students/jobs/**")
                    .hasAnyRole("STUDENT", "RECRUITER", "ADMIN");

                auth.requestMatchers("/api/students/**")
                    .hasRole("STUDENT");

                auth.requestMatchers("/api/applications/**")
                    .hasRole("STUDENT");

                // All other endpoints require authentication.
                auth.anyRequest().authenticated();
            })

            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )

            .exceptionHandling(ex ->
                ex.authenticationEntryPoint((request, response, exception) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json");
                    response.getWriter().write(
                        "{\"error\":\"Unauthorized\","
                        + "\"message\":\"Authentication required\"}"
                    );
                })
            )

            .authenticationProvider(authenticationProvider())

            .addFilterBefore(
                jwtAuthenticationFilter,
                UsernamePasswordAuthenticationFilter.class
            );

        return http.build();
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider =
            new DaoAuthenticationProvider();

        authProvider.setUserDetailsService(customUserDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());

        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private String buildCspDirectives() {
        if (swaggerPublic) {
            return "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; "
                    + "img-src 'self' data:; font-src 'self' data:; frame-ancestors 'none'; object-src 'none'; base-uri 'self'";
        }
        return "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {

        List<String> origins = splitOrigins(corsAllowedOrigins);
        List<String> originPatterns = splitOrigins(corsAllowedOriginPatterns);

        CorsConfiguration configuration = new CorsConfiguration();

        if (!origins.isEmpty()) {
            configuration.setAllowedOrigins(origins);
        }

        if (!originPatterns.isEmpty()) {
            configuration.setAllowedOriginPatterns(originPatterns);
        }

        configuration.setAllowedMethods(Arrays.asList(
            "GET",
            "POST",
            "PUT",
            "PATCH",
            "DELETE",
            "OPTIONS"
        ));

        configuration.setAllowedHeaders(Arrays.asList(
            "Authorization",
            "Content-Type",
            "Accept",
            "Origin",
            "X-Requested-With",
            "Cache-Control"
        ));

        configuration.setExposedHeaders(Arrays.asList(
            "Authorization",
            "Link",
            "X-Total-Count",
            "Retry-After"
        ));

        // Bearer-token auth uses Authorization headers rather than cookies, so credentials
        // are disabled by default and never combined with wildcard origins.
        boolean allowCreds = corsAllowCredentials && !origins.contains("*") && !originPatterns.contains("*");
        configuration.setAllowCredentials(allowCreds);

        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source =
            new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/**", configuration);

        return source;
    }

    private List<String> splitOrigins(String value) {
        if (value == null || value.isBlank()) {
            return Collections.emptyList();
        }

        return Arrays.stream(value.split(","))
            .map(String::trim)
            .filter(origin -> !origin.isEmpty())
            .distinct()
            .collect(Collectors.toList());
    }
}
