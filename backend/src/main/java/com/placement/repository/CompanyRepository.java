package com.placement.repository;

import com.placement.entity.Company;
import com.placement.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface CompanyRepository extends JpaRepository<Company, Long> {
    List<Company> findByRecruiter(User recruiter);
    Optional<Company> findByIdAndRecruiter(Long id, User recruiter);
    Optional<Company> findByNameIgnoreCase(String name);

    /**
     * Batch job-count per company, avoiding an N+1 query pattern.
     * Returns row arrays of [companyId, jobCount].
     */
    @Query("select j.company.id, count(distinct j.id) from Job j where j.company is not null group by j.company.id")
    List<Object[]> countJobsPerCompany();

    @Query("select j.company.id, count(distinct j.id) from Job j where j.company is not null and upper(j.status) = 'ACTIVE' group by j.company.id")
    List<Object[]> countActiveJobsPerCompany();

    @Query("SELECT c FROM Company c LEFT JOIN FETCH c.recruiter")
    List<Company> findAllWithRecruiter();

    @Query("SELECT c FROM Company c LEFT JOIN FETCH c.recruiter WHERE c.id = :id")
    Optional<Company> findWithRecruiterById(@Param("id") Long id);

    List<Company> findByNameIn(Collection<String> names);
    long countByDemoDataTrue();

    @Modifying
    @Query("DELETE FROM Company c WHERE c.demoData = true AND c.demoBatchId = :batchId")
    int deleteDemoBatch(@Param("batchId") String batchId);
}
