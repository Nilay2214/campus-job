package com.placement.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
@Primary
@Slf4j
public class SmsManagerService implements SmsService {

    private final TwilioSmsService twilioSmsService;
    private final MockSmsService mockSmsService;
    private final Environment environment;

    public SmsManagerService(TwilioSmsService twilioSmsService, MockSmsService mockSmsService) {
        this(twilioSmsService, mockSmsService, null);
    }

    @Autowired
    public SmsManagerService(
            TwilioSmsService twilioSmsService,
            MockSmsService mockSmsService,
            Environment environment) {
        this.twilioSmsService = twilioSmsService;
        this.mockSmsService = mockSmsService;
        this.environment = environment;
    }

    @Override
    public boolean sendOtp(String phoneNumber, String message) {
        return sendOtpDetailed(phoneNumber, message) == SmsDeliveryStatus.SENT;
    }

    @Override
    public SmsDeliveryStatus sendOtpDetailed(String phoneNumber, String message) {
        if (twilioSmsService.isConfigured()) {
            return twilioSmsService.sendOtpDetailed(phoneNumber, message);
        }
        if (isProdProfile()) {
            log.error("SMS OTP delivery unavailable in production: Twilio provider is not configured.");
            return SmsDeliveryStatus.FAILED;
        }
        return mockSmsService.sendOtp(phoneNumber, message)
                ? SmsDeliveryStatus.SENT
                : SmsDeliveryStatus.FAILED;
    }

    @Override
    public String getProviderName() {
        return twilioSmsService.isConfigured() ? twilioSmsService.getProviderName() : mockSmsService.getProviderName();
    }

    @Override
    public boolean isDispatchAvailable() {
        return twilioSmsService.isConfigured() || !isProdProfile();
    }

    private boolean isProdProfile() {
        if (environment == null || environment.getActiveProfiles() == null) {
            return false;
        }
        return Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> "prod".equalsIgnoreCase(p));
    }
}
