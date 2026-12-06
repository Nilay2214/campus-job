package com.placement.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Transactional outbox record coordinating external SMS dispatch outside database locks.
 * Payload is stored exclusively as authenticated AES-256-GCM ciphertext; plaintext OTPs
 * are never persisted.
 */
@Entity
@Table(name = "sms_outbox_messages", indexes = {
        @Index(name = "idx_sms_outbox_status_created", columnList = "status, createdAt")
})
@Getter
@Setter
@ToString(exclude = {"encryptedPayload"})
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SmsOutboxMessage {

    public enum OutboxStatus {
        PENDING,
        PROCESSING,
        SENT,
        FAILED,
        AMBIGUOUS,
        EXPIRED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String phoneNumber;

    @Column(name = "encrypted_payload", nullable = false, length = 1024)
    private String encryptedPayload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    @Builder.Default
    private OutboxStatus status = OutboxStatus.PENDING;

    @Column(name = "attempt_count", nullable = false)
    @Builder.Default
    private int attemptCount = 0;

    @Column(name = "usage_quota_date", nullable = false)
    private LocalDate usageQuotaDate;

    @Column(name = "otp_token_id", nullable = false)
    private Long otpTokenId;

    @Column(name = "last_error", length = 255)
    private String lastError;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;
}
