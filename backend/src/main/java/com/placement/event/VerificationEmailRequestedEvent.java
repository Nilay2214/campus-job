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
    @Override
    public String toString() {
        return "VerificationEmailRequestedEvent[userId=" + userId + ", role=" + role + ", rawToken=[REDACTED]]";
    }
}
