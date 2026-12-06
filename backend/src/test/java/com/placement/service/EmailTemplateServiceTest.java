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

        EmailContent studentWelcome = service.welcome("Aarav Sharma", "Student", "https://campus-job-amber.vercel.app/login");
        assertEquals("Welcome to CampusJobs – Your Career Journey Starts Here!", studentWelcome.subject());
        assertTrue(studentWelcome.plainTextBody().contains("Aarav Sharma"));
        assertTrue(studentWelcome.plainTextBody().contains("Discover jobs and internships"));
        assertTrue(studentWelcome.plainTextBody().contains("upload your resume"));
        assertTrue(studentWelcome.plainTextBody().contains("https://campus-job-amber.vercel.app/login"));
        assertTrue(studentWelcome.htmlBody().contains("Login to CampusJobs"));
        assertTrue(studentWelcome.htmlBody().contains("#2563EB"));
        assertTrue(studentWelcome.htmlBody().contains("#FFFFFF"));
        assertTrue(studentWelcome.htmlBody().contains("#F8FAFC"));

        EmailContent recruiterWelcome = service.welcome("Priya Nair", "Recruiter", "https://campus-job-amber.vercel.app/login");
        assertEquals("Welcome to CampusJobs – Start Hiring Talent!", recruiterWelcome.subject());
        assertTrue(recruiterWelcome.plainTextBody().contains("Priya Nair"));
        assertTrue(recruiterWelcome.plainTextBody().contains("company profile"));
        assertTrue(recruiterWelcome.plainTextBody().contains("Post job opportunities"));
        assertTrue(recruiterWelcome.plainTextBody().contains("Review student applications"));
        assertTrue(recruiterWelcome.htmlBody().contains("Login to CampusJobs"));
        assertTrue(recruiterWelcome.htmlBody().contains("https://campus-job-amber.vercel.app/login"));

        EmailContent verify = service.emailVerification("Aarav Sharma", "https://campus-job-amber.vercel.app/verify?t=xyz", 60);
        assertTrue(verify.subject().contains("Verify Your CampusJobs Email"));
        assertTrue(verify.plainTextBody().contains("60 minutes"));
        assertTrue(verify.htmlBody().contains("Verify Email Address"));

        EmailContent verify24h = service.emailVerification("Aarav <script>Sharma</script>", "https://campus-job-amber.vercel.app/verify-email?token=tok24", 1440);
        assertEquals("Verify Your CampusJobs Email Address", verify24h.subject());
        assertTrue(verify24h.plainTextBody().contains("24 hours"));
        assertTrue(verify24h.plainTextBody().contains("did not create a CampusJobs account"));
        assertFalse(verify24h.htmlBody().contains("<script>"));
        assertTrue(verify24h.htmlBody().contains("#2563EB"));
        assertTrue(verify24h.htmlBody().contains("#F8FAFC"));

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
