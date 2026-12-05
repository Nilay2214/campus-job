package com.placement.repository;

import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface StudentProfileRepository extends JpaRepository<StudentProfile, Long> {
    Optional<StudentProfile> findByUser(User user);

    @EntityGraph(attributePaths = {"user"})
    Optional<StudentProfile> findWithUserById(Long id);

    @EntityGraph(attributePaths = {"user"})
    Optional<StudentProfile> findWithUserByUser(User user);
}
