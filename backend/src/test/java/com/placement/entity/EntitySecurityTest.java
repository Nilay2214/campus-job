package com.placement.entity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.hibernate.proxy.HibernateProxy;
import org.hibernate.proxy.LazyInitializer;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EntitySecurityTest {

    @Test
    void entityToStringNeverExposesSensitiveFieldsOrLazyAssociations() {
        User lazyUserProxy = mock(User.class, withSettings().extraInterfaces(HibernateProxy.class));
        LazyInitializer userInit = mock(LazyInitializer.class);
        when(((HibernateProxy) lazyUserProxy).getHibernateLazyInitializer()).thenReturn(userInit);

        User realUser = User.builder()
                .id(1L)
                .email("alice@example.com")
                .password("$2a$10$secretbcryptpasswordhash")
                .tokenVersion(7)
                .role(User.Role.STUDENT)
                .build();
        String userString = realUser.toString();
        assertFalse(userString.contains("secretbcryptpasswordhash"));
        assertFalse(userString.contains("tokenVersion"));

        PasswordResetToken resetToken = PasswordResetToken.builder()
                .id(2L)
                .tokenHash("deadbeef_reset_token_hash_64chars")
                .user(lazyUserProxy)
                .expiry(LocalDateTime.now().plusMinutes(30))
                .build();
        String resetString = resetToken.toString();
        assertFalse(resetString.contains("deadbeef_reset_token_hash_64chars"));
        verifyNoInteractions(lazyUserProxy);

        MobileOtpToken otpToken = MobileOtpToken.builder()
                .id(3L)
                .phoneNumber("+919876543210")
                .otpHash("cafebabe_otp_hash_secret")
                .expiry(LocalDateTime.now().plusMinutes(5))
                .build();
        assertFalse(otpToken.toString().contains("cafebabe_otp_hash_secret"));

        StudentProfile profile = StudentProfile.builder()
                .id(4L)
                .fullName("Alice")
                .user(lazyUserProxy)
                .build();
        profile.toString();
        verifyNoInteractions(lazyUserProxy);

        Company lazyCompany = mock(Company.class, withSettings().extraInterfaces(HibernateProxy.class));
        Company company = Company.builder()
                .id(5L)
                .name("Acme")
                .recruiter(lazyUserProxy)
                .build();
        company.toString();

        Job job = Job.builder()
                .id(6L)
                .title("Backend Dev")
                .salaryMin(BigDecimal.TEN)
                .company(lazyCompany)
                .recruiter(lazyUserProxy)
                .build();
        job.toString();
        verifyNoInteractions(lazyCompany);

        Application app = Application.builder()
                .id(7L)
                .job(job)
                .student(profile)
                .status("PENDING")
                .build();
        assertNotNull(app.toString());
    }

    @Test
    void userJsonSerializationNeverExposesPasswordOrTokenVersion() throws Exception {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        User user = User.builder()
                .id(10L)
                .email("sec@example.com")
                .password("SuperSecretPassword123!")
                .tokenVersion(4)
                .role(User.Role.STUDENT)
                .enabled(true)
                .build();

        String json = mapper.writeValueAsString(user);
        assertFalse(json.contains("SuperSecretPassword123!"));
        assertFalse(json.contains("tokenVersion"));
    }

    @Test
    void entityEqualsAndHashCodeUseIdIdentitySafelyWithoutLazyLoading() {
        User u1 = User.builder().id(10L).email("a@example.com").build();
        User u2 = User.builder().id(10L).email("different@example.com").build();
        User uTransientA = User.builder().email("t1@example.com").build();
        User uTransientB = User.builder().email("t1@example.com").build();

        assertEquals(u1, u2);
        assertEquals(u1.hashCode(), u2.hashCode());
        assertNotEquals(uTransientA, uTransientB);

        Set<User> set = new HashSet<>();
        set.add(uTransientA);
        uTransientA.setId(55L);
        assertTrue(set.contains(uTransientA));
    }
}
