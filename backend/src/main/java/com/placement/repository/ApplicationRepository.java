package com.placement.repository;

import com.placement.entity.Application;
import com.placement.entity.Job;
import com.placement.entity.StudentProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ApplicationRepository extends JpaRepository<Application, Long> {
    List<Application> findByStudent(StudentProfile student);

    boolean existsByStudentIdAndJobId(Long studentId, Long jobId);

    long countByJobId(Long jobId);

    Optional<Application> findByIdAndStudentId(Long id, Long studentId);

// Recruiter-facing queries
    List<Application> findByJobIn(List<Job> jobs);

    Page<Application> findByJobIn(List<Job> jobs, Pageable pageable);

    Page<Application> findByJobIdAndJobIn(Long jobId, List<Job> jobs, Pageable pageable);

    // Recruiter-facing queries with status filter (server-side pagination)
    Page<Application> findByJobInAndStatus(List<Job> jobs, String status, Pageable pageable);

    Page<Application> findByJobIdAndJobInAndStatus(Long jobId, List<Job> jobs, String status, Pageable pageable);

    boolean existsByStudentIdAndJobRecruiterId(Long studentId, Long recruiterId);

    List<Application> findByStudentIdAndJobRecruiterIdOrderByAppliedAtDesc(Long studentId, Long recruiterId);

    @Query("SELECT a.job.id, COUNT(DISTINCT a.id) FROM Application a WHERE a.job IS NOT NULL GROUP BY a.job.id")
    List<Object[]> countApplicationsPerJob();

    @Query("SELECT a.student.id, COUNT(DISTINCT a.id) FROM Application a WHERE a.student IS NOT NULL GROUP BY a.student.id")
    List<Object[]> countApplicationsPerStudent();

    @Query("SELECT a.job.company.id, COUNT(DISTINCT a.id) FROM Application a WHERE a.job IS NOT NULL AND a.job.company IS NOT NULL GROUP BY a.job.company.id")
    List<Object[]> countApplicationsPerCompany();

    @Query("SELECT a.job.recruiter.id, COUNT(DISTINCT a.id) FROM Application a WHERE a.job IS NOT NULL AND a.job.recruiter IS NOT NULL GROUP BY a.job.recruiter.id")
    List<Object[]> countApplicationsPerRecruiter();

    @Query("SELECT a FROM Application a "
            + "LEFT JOIN FETCH a.student s "
            + "LEFT JOIN FETCH s.user "
            + "LEFT JOIN FETCH a.job j "
            + "LEFT JOIN FETCH j.company "
            + "LEFT JOIN FETCH j.recruiter")
    List<Application> findAllWithDetails();

    @Query("SELECT a FROM Application a "
            + "LEFT JOIN FETCH a.student s "
            + "LEFT JOIN FETCH s.user "
            + "LEFT JOIN FETCH a.job j "
            + "LEFT JOIN FETCH j.company "
            + "LEFT JOIN FETCH j.recruiter "
            + "WHERE a.id = :id")
    Optional<Application> findWithDetailsById(@Param("id") Long id);

    @Query("SELECT a FROM Application a "
            + "LEFT JOIN FETCH a.student s "
            + "LEFT JOIN FETCH s.user "
            + "LEFT JOIN FETCH a.job j "
            + "LEFT JOIN FETCH j.company "
            + "WHERE a.job.id = :jobId ORDER BY a.appliedAt DESC, a.id DESC")
    List<Application> findWithDetailsByJobId(@Param("jobId") Long jobId);

    @Query("SELECT a FROM Application a "
            + "LEFT JOIN FETCH a.student s "
            + "LEFT JOIN FETCH s.user u "
            + "LEFT JOIN FETCH a.job j "
            + "LEFT JOIN FETCH j.company "
            + "WHERE u.id = :userId ORDER BY a.appliedAt DESC, a.id DESC")
    List<Application> findWithDetailsByStudentUserId(@Param("userId") Long userId);

    @EntityGraph(attributePaths = {"student", "job"})
    List<Application> findByDemoDataTrueAndDemoBatchId(String demoBatchId);
    List<Application> findByStudentIdIn(Collection<Long> studentIds);
    long countByDemoDataTrue();

    @Modifying
    @Query("DELETE FROM Application a WHERE a.demoData = true AND a.demoBatchId = :batchId")
    int deleteDemoBatch(@Param("batchId") String batchId);
}
