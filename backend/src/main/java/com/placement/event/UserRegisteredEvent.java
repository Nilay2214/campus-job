package com.placement.event;

import com.placement.entity.User;

/**
 * Domain event published when a new Student or Recruiter user account is persisted.
 * Listeners run only after the enclosing database transaction commits.
 */
public record UserRegisteredEvent(
        Long userId,
        String email,
        String fullName,
        User.Role role
) {
    public UserRegisteredEvent(Long userId, String email, String fullName, User.Role role,
                               String rawToken, int expirationMinutes, String unusedPassword) {
        this(userId, email, fullName, role);
    }
}
