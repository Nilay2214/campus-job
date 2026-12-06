package com.placement.service;

import com.placement.service.EmailTemplateService.EmailContent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EmailTemplateServiceTest {

    private final EmailTemplateService service = new EmailTemplateService();

    @Test
    void allFiveTemplates_renderSubjectPlainTextAndBrandedHtml() {
        EmailContent reset = service.passwordReset("https://campus-job-amber.vercel.app/reset-password?token=tok1", 30);
        assertEquals("Campus Job — Password Reset Request", reset.subject());
        assertTrue(reset.plainTextBody().contains("30 minutes"));
        assertTrue(reset.htmlBody().contains("Reset Password"));
        assertTrue(reset.htmlBody().contains("CampusJobs"));

        EmailContent welcome = service.welcome("Aarav Sharma", "Student", "https://campus-job-amber.vercel.app/login");
        assertEquals("Welcome to CampusJobs", welcome.subject());
        assertTrue(welcome.plainTextBody().contains("Aarav Sharma"));
        assertTrue(welcome.htmlBody().contains("Open CampusJobs"));

        EmailContent verify = service.emailVerification("Aarav Sharma", "https://campus-job-amber.vercel.app/verify?t=xyz", 60);
        assertTrue(verify.subject().contains("Verify Your CampusJobs Email"));
        assertTrue(verify.plainTextBody().contains("60 minutes"));
        assertTrue(verify.htmlBody().contains("Verify Email Address"));

        EmailContent applied = service.applicationSubmitted("Aarav", "Backend Engineer", "Acme Corp", "https://campus-job-amber.vercel.app/applications");
        assertEquals("Application Submitted: Backend Engineer", applied.subject());
        assertTrue(applied.htmlBody().contains("Acme Corp"));
        assertTrue(applied.htmlBody().contains("View My Applications"));

        EmailContent statusChanged = service.applicationStatusChanged("Aarav", "Backend Engineer", "Acme Corp", "SHORTLISTED", "https://campus-job-amber.vercel.app/applications");
        assertEquals("Application Status Update: Backend Engineer", statusChanged.subject());
        assertTrue(statusChanged.htmlBody().contains("SHORTLISTED"));
        assertTrue(statusChanged.plainTextBody().contains("SHORTLISTED"));
    }

    @Test
    void htmlTemplates_escapeUserControlledValuesAndRejectUnsafeUrls() {
        String xssName = "<script>alert('xss')</script>";
        String xssRole = "<img src=x onerror=alert(1)>";
        String xssCompany = "Acme & <b>Co</b>";
        String xssStatus = "\"SHORTLISTED\"<svg onload=alert(1)>";
        String unsafeUrl = "javascript:alert(document.cookie)";

        EmailContent welcome = service.welcome(xssName, xssRole, unsafeUrl);
        assertFalse(welcome.htmlBody().contains("<script>"));
        assertFalse(welcome.htmlBody().contains("<img"));
        assertFalse(welcome.htmlBody().contains("javascript:"));
        assertTrue(welcome.htmlBody().contains("&lt;script&gt;"));

        EmailContent statusChanged = service.applicationStatusChanged(
                xssName,
                "SWE <script>",
                xssCompany,
                xssStatus,
                unsafeUrl
        );
        assertFalse(statusChanged.htmlBody().contains("<script>"));
        assertFalse(statusChanged.htmlBody().contains("<svg"));
        assertFalse(statusChanged.htmlBody().contains("javascript:"));
        assertTrue(statusChanged.htmlBody().contains("Acme &amp; &lt;b&gt;Co&lt;/b&gt;"));
    }
}
