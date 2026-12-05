package com.placement.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies production security posture: exact Vercel CORS origin (rejecting localhost and
 * arbitrary preview patterns), strict CSP + HTTPS security headers, disabled public Swagger,
 * and Actuator locked down to /actuator/health.
 */
@SpringBootTest(properties = {
        "app.cors.allowed-origins=https://campus-job-amber.vercel.app",
        "app.cors.allowed-origin-patterns=",
        "app.cors.allow-credentials=false",
        "app.swagger.public=false",
        "springdoc.api-docs.enabled=false",
        "springdoc.swagger-ui.enabled=false",
        "management.endpoints.web.exposure.include=health",
        "management.endpoint.health.show-details=never"
})
@AutoConfigureMockMvc
class ProductionSecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Production CORS permits exact Vercel origin and rejects localhost and preview origins")
    void productionCorsRejectsLocalhostAndArbitraryPreviews() throws Exception {
        MvcResult ok = mockMvc.perform(MockMvcRequestBuilders.options("/api/auth/login")
                        .header("Origin", "https://campus-job-amber.vercel.app")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization,Content-Type")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(ok.getResponse().getHeader("Access-Control-Allow-Origin"))
                .isEqualTo("https://campus-job-amber.vercel.app");

        mockMvc.perform(MockMvcRequestBuilders.options("/api/auth/login")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization,Content-Type"))
                .andExpect(status().isForbidden());

        mockMvc.perform(MockMvcRequestBuilders.options("/api/auth/login")
                        .header("Origin", "https://campus-job-preview-123.vercel.app")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization,Content-Type"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Production mode enforces strict CSP, HTTPS HSTS, clickjacking, and disables public Swagger")
    void productionHeadersAndSwaggerProtection() throws Exception {
        MvcResult healthRes = mockMvc.perform(MockMvcRequestBuilders.get("/actuator/health").secure(true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andReturn();

        assertThat(healthRes.getResponse().getHeader("Strict-Transport-Security"))
                .isEqualTo("max-age=31536000 ; includeSubDomains");
        assertThat(healthRes.getResponse().getHeader("Content-Security-Policy"))
                .isEqualTo("default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'");
        assertThat(healthRes.getResponse().getHeader("X-Frame-Options")).isEqualTo("DENY");
        assertThat(healthRes.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(healthRes.getResponse().getHeader("Referrer-Policy")).isEqualTo("strict-origin-when-cross-origin");

        mockMvc.perform(MockMvcRequestBuilders.get("/swagger-ui/index.html"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(MockMvcRequestBuilders.get("/v3/api-docs"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(MockMvcRequestBuilders.get("/actuator/env"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(MockMvcRequestBuilders.get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());
    }
}
