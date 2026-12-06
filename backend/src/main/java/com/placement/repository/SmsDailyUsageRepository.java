package com.placement.repository;

import com.placement.entity.SmsDailyUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;

@Repository
public interface SmsDailyUsageRepository extends JpaRepository<SmsDailyUsage, LocalDate> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE SmsDailyUsage u SET u.sentCount = u.sentCount + 1 WHERE u.usageDate = :usageDate AND u.sentCount < :limit")
    int incrementIfBelowLimit(@Param("usageDate") LocalDate usageDate, @Param("limit") int limit);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE SmsDailyUsage u SET u.sentCount = u.sentCount - 1 WHERE u.usageDate = :usageDate AND u.sentCount > 0")
    int decrementIfPositive(@Param("usageDate") LocalDate usageDate);
}
