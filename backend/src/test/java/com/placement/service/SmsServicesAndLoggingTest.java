package com.placement.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SmsServicesAndLoggingTest {

    @Test
    void mockSmsService_neverLogsOtpCode() {
        Logger logger = (Logger) LoggerFactory.getLogger(MockSmsService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            MockSmsService mockSms = new MockSmsService();
            String otp = "947261";
            boolean sent = mockSms.sendOtp("+919876543210",
                    "Your Campus Job verification code is " + otp + ". Valid for 5 minutes.");

            assertTrue(sent);
            String joinedLogs = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + "\n" + b);
            assertFalse(joinedLogs.contains(otp), "Raw OTP must never appear in logs");
            assertFalse(joinedLogs.contains("9876543210"), "Unmasked phone number must not appear in logs");
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    void smsManagerService_failsSafelyInProdWhenTwilioUnconfigured() {
        TwilioSmsService twilio = mock(TwilioSmsService.class);
        MockSmsService mockSms = mock(MockSmsService.class);
        when(twilio.isConfigured()).thenReturn(false);

        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        SmsManagerService manager = new SmsManagerService(twilio, mockSms, prodEnv);

        assertFalse(manager.sendOtp("+919876543210", "OTP 123456"));
        verifyNoInteractions(mockSms);
    }

    @Test
    void smsManagerService_usesMockInDevWhenTwilioUnconfigured() {
        TwilioSmsService twilio = mock(TwilioSmsService.class);
        MockSmsService mockSms = mock(MockSmsService.class);
        when(twilio.isConfigured()).thenReturn(false);
        when(mockSms.sendOtp("+919876543210", "OTP 123456")).thenReturn(true);

        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("dev");
        SmsManagerService manager = new SmsManagerService(twilio, mockSms, devEnv);

        assertTrue(manager.sendOtp("+919876543210", "OTP 123456"));
        verify(mockSms).sendOtp("+919876543210", "OTP 123456");
    }
}
