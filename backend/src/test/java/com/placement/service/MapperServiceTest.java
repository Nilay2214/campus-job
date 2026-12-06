package com.placement.service;

import com.placement.dto.ApplicationDTO;
import com.placement.entity.Application;
import com.placement.entity.Company;
import com.placement.entity.Job;
import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class MapperServiceTest {

    private final MapperService mapperService = new MapperService();

    @Test
    void applicationToDTO_mapsAllAvailableStudentProfileSnapshotFields() {
        User studentUser = User.builder().id(10L).email("student@example.com").build();
        StudentProfile student = StudentProfile.builder()
                .id(103L)
                .user(studentUser)
                .fullName("Aarav Sharma")
                .phone("9876543210")
                .branch("CSE")
                .cgpa("8.9")
                .skills("Java, Spring Boot, React")
                .resumeUrl("/api/resumes/student/103")
                .graduationYear("2026")
                .linkedInUrl("https://linkedin.com/in/aarav")
                .githubUrl("https://github.com/aarav")
                .portfolioUrl("https://aarav.dev")
                .address("Pune, India")
                .aboutMe("Full stack developer interested in distributed systems.")
                .build();

        Company company = Company.builder().id(5L).name("Acme Corp").build();
        Job job = Job.builder().id(12L).title("Software Engineer").company(company).build();
        Application application = Application.builder()
                .id(44L)
                .status("SHORTLISTED")
                .appliedAt(LocalDateTime.now())
                .job(job)
                .student(student)
                .build();

        ApplicationDTO dto = mapperService.applicationToDTO(application);

        assertNotNull(dto);
        assertEquals(103L, dto.getStudentId());
        assertEquals("2026", dto.getStudentGraduationYear());
        assertEquals("https://linkedin.com/in/aarav", dto.getStudentLinkedInUrl());
        assertEquals("https://github.com/aarav", dto.getStudentGithubUrl());
        assertEquals("https://aarav.dev", dto.getStudentPortfolioUrl());
        assertEquals("Pune, India", dto.getStudentAddress());
        assertEquals("Full stack developer interested in distributed systems.", dto.getStudentAboutMe());
    }
}
