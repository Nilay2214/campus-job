package com.placement.repository;

import com.placement.entity.SmsOutboxMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface SmsOutboxMessageRepository extends JpaRepository<SmsOutboxMessage, Long> {

    Optional<SmsOutboxMessage> findTopByOtpTokenIdOrderByIdDesc(Long otpTokenId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE SmsOutboxMessage m SET m.status = com.placement.entity.SmsOutboxMessage$OutboxStatus.PROCESSING, " +
           "m.attemptCount = m.attemptCount + 1, m.updatedAt = :now " +
           "WHERE m.id = :id AND m.status = com.placement.entity.SmsOutboxMessage$OutboxStatus.PENDING")
    int claimPendingForDispatch(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE SmsOutboxMessage m SET m.status = :status, m.lastError = :error, m.updatedAt = :now, m.sentAt = :sentAt " +
           "WHERE m.id = :id")
    int updateDeliveryOutcome(
            @Param("id") Long id,
            @Param("status") SmsOutboxMessage.OutboxStatus status,
            @Param("error") String error,
            @Param("now") LocalDateTime now,
            @Param("sentAt") LocalDateTime sentAt);

    @Modifying
    @Query("DELETE FROM SmsOutboxMessage m WHERE m.createdAt < :cutoff AND m.status <> com.placement.entity.SmsOutboxMessage$OutboxStatus.PROCESSING")
    int deleteStaleOutboxMessages(@Param("cutoff") LocalDateTime cutoff);
}
