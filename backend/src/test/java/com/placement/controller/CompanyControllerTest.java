package com.placement.controller;

import com.placement.config.CustomUserDetailsService;
import com.placement.config.JwtAuthenticationFilter;
import com.placement.config.JwtUtil;
import com.placement.config.SecurityConfig;
import com.placement.dto.CompanyResponse;
import com.placement.exception.GlobalExceptionHandler;
import com.placement.exception.ResourceNotFoundException;
import com.placement.service.CompanyService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = CompanyController.class)
@Import({GlobalExceptionHandler.class, SecurityConfig.class})
class CompanyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CompanyService companyService;

    @MockBean
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @MockBean
    private JwtUtil jwtUtil;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @BeforeEach
    void setUp() throws Exception {
        doAnswer(invocation -> {
            HttpServletRequest request = invocation.getArgument(0);
            HttpServletResponse response = invocation.getArgument(1);
            FilterChain chain = invocation.getArgument(2);
            chain.doFilter(request, response);
            return null;
        }).when(jwtAuthenticationFilter).doFilter(any(), any(), any());
    }

    @Test
    @DisplayName("ADMIN can view all companies and single company by ID")
    @WithMockUser(roles = {"ADMIN"})
    void admin_canViewCompanies() throws Exception {
        CompanyResponse company = CompanyResponse.builder()
                .id(12L)
                .name("Acme Corp")
                .recruiterEmail("recruiter@placement.com")
                .build();

        when(companyService.getMyCompanies()).thenReturn(List.of(company));
        when(companyService.getCompany(12L)).thenReturn(company);

        mockMvc.perform(get("/api/recruiters/companies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(12))
                .andExpect(jsonPath("$[0].name").value("Acme Corp"));

        mockMvc.perform(get("/api/recruiters/companies/12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.name").value("Acme Corp"));
    }

    @Test
    @DisplayName("RECRUITER sees owned companies and receives 404 when requesting unowned company")
    @WithMockUser(roles = {"RECRUITER"})
    void recruiter_restrictedToOwnedCompanies() throws Exception {
        CompanyResponse owned = CompanyResponse.builder().id(5L).name("Owned Co").build();
        when(companyService.getMyCompanies()).thenReturn(List.of(owned));
        when(companyService.getCompany(99L))
                .thenThrow(new ResourceNotFoundException("Company not found or not owned by you"));

        mockMvc.perform(get("/api/recruiters/companies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5));

        mockMvc.perform(get("/api/recruiters/companies/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Company not found or not owned by you"));
    }

    @Test
    @DisplayName("STUDENT is forbidden from recruiter/admin company management endpoints")
    @WithMockUser(roles = {"STUDENT"})
    void student_isForbidden() throws Exception {
        mockMvc.perform(get("/api/recruiters/companies"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/recruiters/companies/5"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Unauthenticated request to /api/recruiters/companies returns 401")
    void unauthenticated_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/recruiters/companies"))
                .andExpect(status().isUnauthorized());
    }
}
