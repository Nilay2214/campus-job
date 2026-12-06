package com.placement.service;

public interface SmsService {
    boolean sendOtp(String phoneNumber, String message);
    String getProviderName();

    default boolean isDispatchAvailable() {
        return true;
    }
}
