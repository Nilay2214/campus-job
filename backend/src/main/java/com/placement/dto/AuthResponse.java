package com.placement.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {
    private String token;
    private String role;
    private String message;
    private Boolean requiresEmailVerification;
    private Boolean verified;
    private String onboardingToken;
    private Boolean requiresPhoneOnboarding;
    private Boolean phoneVerified;
    private String pendingPhoneNumber;
    private String phoneNumber;
}
