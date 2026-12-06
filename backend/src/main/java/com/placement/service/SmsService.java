package com.placement.service;

public interface SmsService {
    boolean sendOtp(String phoneNumber, String message);
    String getProviderName();

    default SmsDeliveryStatus sendOtpDetailed(String phoneNumber, String message) {
        return sendOtp(phoneNumber, message) ? SmsDeliveryStatus.SENT : SmsDeliveryStatus.FAILED;
    }

    default boolean isDispatchAvailable() {
        return true;
    }
}
