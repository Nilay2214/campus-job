package com.placement.repository;

import com.placement.entity.MobileOtpToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface MobileOtpTokenRepository extends JpaRepository<MobileOtpToken, Long> {

    Optional<MobileOtpToken> findTopByPhoneNumberAndUsedFalseOrderByCreatedAtDesc(String phoneNumber);

    Optional<MobileOtpToken> findTopByPhoneNumberOrderByCreatedAtDescIdDesc(String phoneNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM MobileOtpToken t WHERE t.phoneNumber = :phoneNumber AND t.used = false ORDER BY t.createdAt DESC, t.id DESC")
    List<MobileOtpToken> findActiveByPhoneNumberForUpdate(@Param("phoneNumber") String phoneNumber);

    long countByPhoneNumberAndCreatedAtAfter(String phoneNumber, LocalDateTime since);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE MobileOtpToken t SET t.used = true WHERE t.phoneNumber = :phoneNumber AND t.used = false")
    int invalidateActiveTokensForPhone(@Param("phoneNumber") String phoneNumber);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE MobileOtpToken t SET t.used = true WHERE t.phoneNumber = :phoneNumber AND t.used = false AND t.id <> :excludeId")
    int invalidateOtherActiveTokensForPhone(@Param("phoneNumber") String phoneNumber, @Param("excludeId") Long excludeId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE MobileOtpToken t SET t.used = true WHERE t.id = :id AND t.used = false AND t.attempts < :maxAttempts AND t.expiry > :now")
    int consumeValidOtp(@Param("id") Long id, @Param("maxAttempts") int maxAttempts, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE MobileOtpToken t SET t.attempts = t.attempts + 1, t.used = CASE WHEN (t.attempts + 1) >= :maxAttempts THEN true ELSE t.used END WHERE t.id = :id AND t.used = false")
    int incrementFailedAttempts(@Param("id") Long id, @Param("maxAttempts") int maxAttempts);

    @Modifying
    @Query("DELETE FROM MobileOtpToken t WHERE t.createdAt < :cutoff AND (t.used = true OR t.expiry < :now)")
    int deleteStaleTokens(@Param("cutoff") LocalDateTime cutoff, @Param("now") LocalDateTime now);
}
