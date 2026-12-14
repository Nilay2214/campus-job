package com.placement.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;

@Entity
@Table(name = "users")
@Getter
@Setter
@ToString(exclude = {"password", "tokenVersion"})
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Builder.Default
    private boolean enabled = false;

    @Column(length = 120)
    private String fullName;

    @Column(length = 20)
    private String phoneNumber;

    @Column(length = 20)
    private String pendingPhoneNumber;

    @Builder.Default
    @Column(nullable = false)
    private boolean phoneVerified = false;

    /**
     * Nullable tri-state for backward compatibility with existing TiDB accounts:
     * NULL/TRUE = onboarding complete, FALSE = onboarding still requires a mobile number.
     */
    @Column(name = "onboarding_completed")
    private Boolean onboardingCompleted;

    /**
     * Nullable intentional tri-state for zero-downtime compatibility with existing TiDB users:
     * NULL = legacy user treated as verified, TRUE = verified, FALSE = pending email verification.
     */
    @Column(name = "email_verified")
    private Boolean emailVerified;

    @Builder.Default
    @Column(name = "token_version", nullable = false, columnDefinition = "INTEGER NOT NULL DEFAULT 0")
    @JsonIgnore
    private Integer tokenVersion = 0;

    @Builder.Default
    @Column(name = "is_demo_data", nullable = false, columnDefinition = "BOOLEAN NOT NULL DEFAULT FALSE")
    private boolean demoData = false;

    @Column(length = 255)
    private String firebaseUid;

    @Column(length = 255)
    private String googleId;

    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "demo_batch_id", length = 64)
    private String demoBatchId;

    @PrePersist
    protected void onCreate() {
        if (tokenVersion == null || tokenVersion < 0) {
            tokenVersion = 0;
        }
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public void incrementTokenVersion() {
        this.tokenVersion = (this.tokenVersion == null ? 0 : this.tokenVersion) + 1;
    }

    public boolean isEmailVerificationPending() {
        return Boolean.FALSE.equals(this.emailVerified);
    }

    public boolean isEmailEffectivelyVerified() {
        return !Boolean.FALSE.equals(this.emailVerified);
    }

    public boolean isPhoneOnboardingRequired() {
        return (role == Role.STUDENT || role == Role.RECRUITER)
                && Boolean.FALSE.equals(onboardingCompleted);
    }

    @Override
    public final boolean equals(Object o) {
        if (this == o) return true;
        if (o == null) return false;
        Class<?> oEffectiveClass = o instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass() : o.getClass();
        Class<?> thisEffectiveClass = this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass() : this.getClass();
        if (thisEffectiveClass != oEffectiveClass) return false;
        User other = (User) o;
        return getId() != null && Objects.equals(getId(), other.getId());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode() : getClass().hashCode();
    }

    public enum Role {
        ADMIN, STUDENT, RECRUITER
    }
}
