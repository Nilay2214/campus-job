package com.placement.repository;

import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface StudentProfileRepository extends JpaRepository<StudentProfile, Long> {
    Optional<StudentProfile> findByUser(User user);

    @EntityGraph(attributePaths = {"user"})
    Optional<StudentProfile> findWithUserById(Long id);

    @EntityGraph(attributePaths = {"user"})
    Optional<StudentProfile> findWithUserByUser(User user);

    @EntityGraph(attributePaths = {"user"})
    Optional<StudentProfile> findWithUserByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT sp FROM StudentProfile sp WHERE sp.user.id = :userId")
    Optional<StudentProfile> findByUserIdForUpdate(@Param("userId") Long userId);

    List<StudentProfile> findByUserIdIn(Collection<Long> userIds);
    long countByDemoDataTrue();

    @Modifying
    @Query("DELETE FROM StudentProfile sp WHERE sp.demoData = true AND sp.demoBatchId = :batchId")
    int deleteDemoBatch(@Param("batchId") String batchId);
}
