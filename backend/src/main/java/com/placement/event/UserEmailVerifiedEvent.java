package com.placement.event;

import com.placement.entity.User;

/**
 * Domain event published when an unverified Student or Recruiter successfully completes email verification.
 */
public record UserEmailVerifiedEvent(
        Long userId,
        String email,
        String fullName,
        User.Role role
) {
}
