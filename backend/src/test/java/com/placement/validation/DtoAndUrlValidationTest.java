package com.placement.validation;

import com.placement.dto.CompanyRequest;
import com.placement.dto.JobRequest;
import com.placement.dto.MobileOtpRequest;
import com.placement.dto.MobileOtpVerifyRequest;
import com.placement.dto.RegisterRequest;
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

    @Test
    void mobileOtpRequests_acceptFormattedIndianAndInternationalE164_andRejectMalformed() {
        String[] validPhones = {
                "+91 9876543210",
                "98765-43210",
                "(+91) 98765-43210",
                "9876543210",
                "+919876543210",
                "+1 415-555-2671"
        };
        for (String phone : validPhones) {
            assertTrue(validator.validate(new MobileOtpRequest(phone)).isEmpty(),
                    "Expected valid MobileOtpRequest for: " + phone);
            assertTrue(validator.validate(new MobileOtpVerifyRequest(phone, "123456")).isEmpty(),
                    "Expected valid MobileOtpVerifyRequest for: " + phone);
        }

        String[] invalidPhones = {
                "",
                "123",
                "4155552671",
                "0123456789",
                "+91 12345",
                "+91 1234567890",
                "91+9876543210",
                "invalid-phone"
        };
        for (String phone : invalidPhones) {
            assertFalse(validator.validate(new MobileOtpRequest(phone)).isEmpty(),
                    "Expected violation on MobileOtpRequest for: " + phone);
            assertFalse(validator.validate(new MobileOtpVerifyRequest(phone, "123456")).isEmpty(),
                    "Expected violation on MobileOtpVerifyRequest for: " + phone);
        }

        assertFalse(validator.validate(new MobileOtpVerifyRequest("+91 9876543210", "12345")).isEmpty());
        assertFalse(validator.validate(new MobileOtpVerifyRequest("+91 9876543210", "abcdef")).isEmpty());
    }

    @Test
    void registerRequest_requiresValidPhoneNumber() {
        RegisterRequest req = new RegisterRequest();
        req.setFullName("Test Student");
        req.setEmail("student@example.com");
        req.setPassword("StrongPass@123");
        req.setRole("STUDENT");

        assertTrue(validator.validate(req).isEmpty(), "Optional blank/null phoneNumber is allowed at registration");

        req.setPhoneNumber("4155552671");
        assertFalse(validator.validate(req).isEmpty(), "Non-Indian 10-digit number without + must fail");

        req.setPhoneNumber("(+91) 98765-43210");
        assertTrue(validator.validate(req).isEmpty(), "Formatted Indian mobile number must pass");
    }
}
