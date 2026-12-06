package com.placement.service;

import com.placement.dto.CompanyRequest;
import com.placement.dto.CompanyResponse;
import com.placement.entity.Company;
import com.placement.entity.Job;
import com.placement.entity.User;
import com.placement.exception.ResourceNotFoundException;
import com.placement.repository.CompanyRepository;
import com.placement.repository.JobRepository;
import com.placement.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CompanyServiceTest {

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private JobRepository jobRepository;

    private MapperService mapperService;
    private CompanyService companyService;

    @BeforeEach
    void setUp() {
        mapperService = new MapperService();
        companyService = new CompanyService(companyRepository, userRepository, jobRepository, mapperService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String email) {
        SecurityContext ctx = mock(SecurityContext.class);
        Authentication auth = mock(Authentication.class);
        when(auth.getName()).thenReturn(email);
        when(ctx.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(ctx);
    }

    @Test
    void getMyCompanies_asAdmin_returnsAllCompanies() {
        User admin = User.builder().id(1L).email("admin@placement.com").role(User.Role.ADMIN).build();
        User recruiter = User.builder().id(2L).email("recruiter@placement.com").role(User.Role.RECRUITER).build();
        Company c1 = Company.builder().id(10L).name("Acme Corp").recruiter(recruiter).build();
        Company c2 = Company.builder().id(11L).name("Beta Tech").recruiter(recruiter).build();

        authenticateAs(admin.getEmail());
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(companyRepository.findAll()).thenReturn(List.of(c1, c2));

        List<CompanyResponse> result = companyService.getMyCompanies();

        assertEquals(2, result.size());
        verify(companyRepository).findAll();
        verify(companyRepository, never()).findByRecruiter(any());
    }

    @Test
    void getCompany_asAdmin_allowsViewingAnyCompany() {
        User admin = User.builder().id(1L).email("admin@placement.com").role(User.Role.ADMIN).build();
        User recruiter = User.builder().id(2L).email("recruiter@placement.com").role(User.Role.RECRUITER).build();
        Company company = Company.builder().id(42L).name("Acme Corp").recruiter(recruiter).build();

        authenticateAs(admin.getEmail());
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        when(companyRepository.findById(42L)).thenReturn(Optional.of(company));

        CompanyResponse response = companyService.getCompany(42L);

        assertEquals(42L, response.getId());
        assertEquals("Acme Corp", response.getName());
        assertEquals("recruiter@placement.com", response.getRecruiterEmail());
        verify(companyRepository).findById(42L);
    }

    @Test
    void getMyCompanies_asRecruiter_returnsOnlyOwnedCompanies() {
        User recruiter = User.builder().id(2L).email("recruiter@placement.com").role(User.Role.RECRUITER).build();
        Company owned = Company.builder().id(10L).name("Acme Corp").recruiter(recruiter).build();

        authenticateAs(recruiter.getEmail());
        when(userRepository.findByEmail(recruiter.getEmail())).thenReturn(Optional.of(recruiter));
        when(companyRepository.findByRecruiter(recruiter)).thenReturn(List.of(owned));

        List<CompanyResponse> result = companyService.getMyCompanies();

        assertEquals(1, result.size());
        assertEquals("Acme Corp", result.get(0).getName());
        verify(companyRepository).findByRecruiter(recruiter);
        verify(companyRepository, never()).findAll();
    }

    @Test
    void getCompany_asRecruiterForOtherRecruitersCompany_throwsResourceNotFound() {
        User recruiter = User.builder().id(2L).email("recruiter@placement.com").role(User.Role.RECRUITER).build();

        authenticateAs(recruiter.getEmail());
        when(userRepository.findByEmail(recruiter.getEmail())).thenReturn(Optional.of(recruiter));
        when(companyRepository.findByIdAndRecruiter(99L, recruiter)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> companyService.getCompany(99L));
        verify(companyRepository, never()).findById(99L);
    }

    @Test
    void updateCompany_asNonOwner_throwsResourceNotFound() {
        User recruiter = User.builder().id(2L).email("recruiter@placement.com").role(User.Role.RECRUITER).build();
        CompanyRequest request = CompanyRequest.builder().name("Hijacked").build();

        authenticateAs(recruiter.getEmail());
        when(userRepository.findByEmail(recruiter.getEmail())).thenReturn(Optional.of(recruiter));
        when(companyRepository.findByIdAndRecruiter(99L, recruiter)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> companyService.updateCompany(99L, request));
        verify(companyRepository, never()).save(any());
    }

    @Test
    void deleteCompany_whenCompanyHasJobs_throwsIllegalStateException() {
        User recruiter = User.builder().id(2L).email("recruiter@placement.com").role(User.Role.RECRUITER).build();
        Company owned = Company.builder().id(10L).name("Acme Corp").recruiter(recruiter).build();
        Job postedJob = Job.builder().id(5L).title("SWE").company(owned).recruiter(recruiter).build();

        authenticateAs(recruiter.getEmail());
        when(userRepository.findByEmail(recruiter.getEmail())).thenReturn(Optional.of(recruiter));
        when(companyRepository.findByIdAndRecruiter(10L, recruiter)).thenReturn(Optional.of(owned));
        when(jobRepository.findByCompanyIdOrderByCreatedAtDesc(10L)).thenReturn(List.of(postedJob));

        assertThrows(IllegalStateException.class, () -> companyService.deleteCompany(10L));
        verify(companyRepository, never()).delete(any());
    }

    @Test
    void deleteCompany_whenOwnedAndNoJobs_deletesCleanly() {
        User recruiter = User.builder().id(2L).email("recruiter@placement.com").role(User.Role.RECRUITER).build();
        Company owned = Company.builder().id(10L).name("Acme Corp").recruiter(recruiter).build();

        authenticateAs(recruiter.getEmail());
        when(userRepository.findByEmail(recruiter.getEmail())).thenReturn(Optional.of(recruiter));
        when(companyRepository.findByIdAndRecruiter(10L, recruiter)).thenReturn(Optional.of(owned));
        when(jobRepository.findByCompanyIdOrderByCreatedAtDesc(10L)).thenReturn(List.of());

        companyService.deleteCompany(10L);

        verify(companyRepository).delete(owned);
    }
}
