package com.placement.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;

import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(name = "mobile_otp_tokens", indexes = {
        @Index(name = "idx_phone_created", columnList = "phoneNumber, createdAt")
})
@Getter
@Setter
@ToString(exclude = {"otpHash"})
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MobileOtpToken {

    public static final String PURPOSE_LOGIN = "LOGIN";
    public static final String PURPOSE_LINK_PHONE = "LINK_PHONE";
    public static final String PURPOSE_PHONE_ONBOARDING = "PHONE_ONBOARDING";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String phoneNumber;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "purpose", length = 24)
    private String purpose;

    @Column(nullable = false)
    private String otpHash;

    @Column(nullable = false)
    private LocalDateTime expiry;

    @Builder.Default
    private int attempts = 0;

    @Column(nullable = false, columnDefinition = "INT NOT NULL DEFAULT 0")
    @Builder.Default
    private int resendCount = 0;

    @Builder.Default
    private boolean used = false;

    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Override
    public final boolean equals(Object o) {
        if (this == o) return true;
        if (o == null) return false;
        Class<?> oEffectiveClass = o instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass() : o.getClass();
        Class<?> thisEffectiveClass = this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass() : this.getClass();
        if (thisEffectiveClass != oEffectiveClass) return false;
        MobileOtpToken other = (MobileOtpToken) o;
        return getId() != null && Objects.equals(getId(), other.getId());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode() : getClass().hashCode();
    }
}
