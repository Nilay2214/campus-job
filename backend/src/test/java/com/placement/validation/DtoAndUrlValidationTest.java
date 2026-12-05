package com.placement.validation;

import com.placement.dto.CompanyRequest;
import com.placement.dto.JobRequest;
import com.placement.dto.StudentProfileRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DtoAndUrlValidationTest {

    private static Validator validator;

    @BeforeAll
    static void initValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    private CompanyRequest baseCompany(String website, String logo) {
        return CompanyRequest.builder()
                .name("Acme Corp")
                .industry("Tech")
                .website(website)
                .logo(logo)
                .build();
    }

    @Test
    void companyRequest_acceptsHttpsHttpAndOptionalNullEmptyUrls() {
        assertTrue(validator.validate(baseCompany("https://acme.com/careers", "https://acme.com/logo.png")).isEmpty());
        assertTrue(validator.validate(baseCompany("http://acme.com", "http://cdn.acme.com/logo.png")).isEmpty());
        assertTrue(validator.validate(baseCompany(null, null)).isEmpty());
        assertTrue(validator.validate(baseCompany("", "   ")).isEmpty());
    }

    @Test
    void companyRequest_rejectsUnsafeSchemesAndMalformedUrls() {
        String[] unsafe = {
                "javascript:alert(1)",
                "JAVASCRIPT:alert(document.domain)",
                "java\tscript:alert(1)",
                "data:text/html,<script>alert(1)</script>",
                "vbscript:msgbox(1)",
                "ftp://acme.com/file",
                "not a valid url",
                "https:///missing-host"
        };
        for (String url : unsafe) {
            Set<ConstraintViolation<CompanyRequest>> websiteViolations = validator.validate(baseCompany(url, null));
            assertFalse(websiteViolations.isEmpty(), "Expected website violation for: " + url);

            Set<ConstraintViolation<CompanyRequest>> logoViolations = validator.validate(baseCompany(null, url));
            assertFalse(logoViolations.isEmpty(), "Expected logo violation for: " + url);
        }
    }

    @Test
    void studentProfileRequest_enforcesStrictHttpHttpsAllowlistWhileKeepingOptionalEmpty() {
        StudentProfileRequest valid = new StudentProfileRequest();
        valid.setFullName("Alice Student");
        valid.setLinkedInUrl("https://linkedin.com/in/alice");
        valid.setGithubUrl("http://github.com/alice");
        valid.setPortfolioUrl("");
        assertTrue(validator.validate(valid).isEmpty());

        valid.setPortfolioUrl("java\tscript:alert(1)");
        assertFalse(validator.validate(valid).isEmpty());
    }

    @Test
    void jobRequest_validatesStatusAndSalaryRange() {
        JobRequest req = JobRequest.builder()
                .title("Software Engineer")
                .description("Build APIs")
                .location("Remote")
                .employmentType("FULL_TIME")
                .deadline(LocalDateTime.now().plusDays(10))
                .companyId(1L)
                .salaryMin(new BigDecimal("500000"))
                .salaryMax(new BigDecimal("900000"))
                .status("ACTIVE")
                .build();
        assertTrue(validator.validate(req).isEmpty());

        req.setStatus("HACKED");
        assertFalse(validator.validate(req).isEmpty());

        req.setStatus("ACTIVE");
        req.setSalaryMax(new BigDecimal("400000"));
        assertFalse(validator.validate(req).isEmpty());
    }
}
