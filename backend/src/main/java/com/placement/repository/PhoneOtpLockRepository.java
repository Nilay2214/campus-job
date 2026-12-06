package com.placement.repository;

import com.placement.entity.PhoneOtpLock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PhoneOtpLockRepository extends JpaRepository<PhoneOtpLock, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM PhoneOtpLock l WHERE l.phoneNumber = :phoneNumber")
    Optional<PhoneOtpLock> findByPhoneNumberForUpdate(@Param("phoneNumber") String phoneNumber);
}
