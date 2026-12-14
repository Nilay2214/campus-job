package com.placement.event;

import com.placement.entity.User;

/**
 * Domain event published when a verification email should be dispatched after transaction commit.
 */
public record VerificationEmailRequestedEvent(
        Long userId,
        String email,
        String fullName,
        User.Role role,
        String rawToken,
        int expirationHours
) {
    public VerificationEmailRequestedEvent(Long userId, String email, String fullName,
                                           String rawToken, int expirationMinutes) {
        this(userId, email, fullName, null, rawToken, expirationMinutes);
    }
    @Override
    public String toString() {
        return "VerificationEmailRequestedEvent[userId=" + userId + ", role=" + role + ", rawToken=[REDACTED]]";
    }
}
