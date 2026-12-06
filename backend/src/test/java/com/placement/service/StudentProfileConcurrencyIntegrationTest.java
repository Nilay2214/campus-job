package com.placement.service;

import com.placement.config.AppUserDetails;
import com.placement.config.JwtUtil;
import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import com.placement.repository.StudentProfileRepository;
import com.placement.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class StudentProfileConcurrencyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StudentProfileRepository studentProfileRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private StudentProfileInitializer studentProfileInitializer;

    @MockBean
    private JavaMailSender mailSender;

    @MockBean
    private FirebaseTokenVerifier firebaseTokenVerifier;

    private User createVerifiedStudent(String prefix) {
        String email = prefix + System.nanoTime() + "@example.com";
        return userRepository.save(User.builder()
                .fullName("Test Student")
                .email(email)
                .password(passwordEncoder.encode("Password@123"))
                .role(User.Role.STUDENT)
                .enabled(true)
                .emailVerified(true)
                .build());
    }

    @BeforeEach
    void resetSetup() {
        // Keep H2 state isolated per test using unique users.
    }

    @Test
    void existingStudentProfileRetrieval_returnsExistingWithoutOverwritingOrDuplicating() throws Exception {
        User student = createVerifiedStudent("existing_prof");
        StudentProfile existing = studentProfileRepository.save(StudentProfile.builder()
                .user(student)
                .fullName("Saved Student Name")
                .department("Computer Science")
                .cgpa("9.1")
                .skills("Java, Spring Boot")
                .resumeUrl("/uploads/resumes/existing.pdf")
                .build());
        String jwt = jwtUtil.generateToken(AppUserDetails.from(student));

        mockMvc.perform(get("/api/students/profile")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(existing.getId()))
                .andExpect(jsonPath("$.email").value(student.getEmail()))
                .andExpect(jsonPath("$.fullName").value("Saved Student Name"))
                .andExpect(jsonPath("$.department").value("Computer Science"))
                .andExpect(jsonPath("$.cgpa").value("9.1"))
                .andExpect(jsonPath("$.skills").value("Java, Spring Boot"))
                .andExpect(jsonPath("$.resumeUrl").value("/uploads/resumes/existing.pdf"));
    }

    @Test
    void firstTimeInitializationAndRepeatedGetRequests_return200AndKeepSingleProfile() throws Exception {
        User student = createVerifiedStudent("first_time_prof");
        String jwt = jwtUtil.generateToken(AppUserDetails.from(student));
        assertTrue(studentProfileRepository.findByUser(student).isEmpty());

        mockMvc.perform(get("/api/students/profile")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(student.getEmail()))
                .andExpect(jsonPath("$.id").isNumber());

        StudentProfile created = studentProfileRepository.findByUser(student).orElseThrow();

        mockMvc.perform(get("/api/students/profile")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.getId()))
                .andExpect(jsonPath("$.email").value(student.getEmail()));

        long profileCountForUser = studentProfileRepository.findAll().stream()
                .filter(p -> p.getUser() != null && student.getId().equals(p.getUser().getId()))
                .count();
        assertEquals(1L, profileCountForUser);
    }

    @Test
    void concurrentDashboardProfileAndApplicationsRequests_doNotReturn409OrCreateDuplicates() throws Exception {
        User student = createVerifiedStudent("concurrent_dash");
        String jwt = jwtUtil.generateToken(AppUserDetails.from(student));

        ExecutorService pool = Executors.newFixedThreadPool(3);
        CountDownLatch ready = new CountDownLatch(3);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Integer> getProfileCall = () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            MvcResult res = mockMvc.perform(get("/api/students/profile")
                            .header("Authorization", "Bearer " + jwt))
                    .andReturn();
            return res.getResponse().getStatus();
        };

        Callable<Integer> getApplicationsCall = () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            MvcResult res = mockMvc.perform(get("/api/applications")
                            .header("Authorization", "Bearer " + jwt))
                    .andReturn();
            return res.getResponse().getStatus();
        };

        Future<Integer> f1 = pool.submit(getProfileCall);
        Future<Integer> f2 = pool.submit(getApplicationsCall);
        Future<Integer> f3 = pool.submit(getProfileCall);

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        List<Integer> statuses = List.of(
                f1.get(15, TimeUnit.SECONDS),
                f2.get(15, TimeUnit.SECONDS),
                f3.get(15, TimeUnit.SECONDS)
        );
        pool.shutdownNow();

        assertEquals(List.of(200, 200, 200), statuses,
                "All concurrent initial profile/application GETs must return HTTP 200, never 409");

        long count = studentProfileRepository.findAll().stream()
                .filter(p -> p.getUser() != null && student.getId().equals(p.getUser().getId()))
                .count();
        assertEquals(1L, count, "Exactly one StudentProfile row must exist for the user");
    }

    @Test
    void concurrentMixedReadAndWriteInitialization_preservesSingleProfileAndUpdatedFields() throws Exception {
        User student = createVerifiedStudent("concurrent_rw");
        String jwt = jwtUtil.generateToken(AppUserDetails.from(student));

        String profilePayload = """
                {
                  "fullName": "Aarav Mehta",
                  "phone": "9876543210",
                  "department": "Information Technology",
                  "branch": "IT",
                  "cgpa": "8.9",
                  "skills": "Java, Spring Boot, TiDB",
                  "graduationYear": "2026"
                }
                """;

        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Integer> getProfileCall = () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            return mockMvc.perform(get("/api/students/profile")
                            .header("Authorization", "Bearer " + jwt))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        };

        Callable<Integer> getApplicationsCall = () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            return mockMvc.perform(get("/api/applications")
                            .header("Authorization", "Bearer " + jwt))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        };

        Callable<Integer> postProfileCall = () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            return mockMvc.perform(post("/api/students/profile")
                            .header("Authorization", "Bearer " + jwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(profilePayload))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        };

        Future<Integer> f1 = pool.submit(getProfileCall);
        Future<Integer> f2 = pool.submit(getApplicationsCall);
        Future<Integer> f3 = pool.submit(postProfileCall);
        Future<Integer> f4 = pool.submit(getApplicationsCall);

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        List<Integer> statuses = List.of(
                f1.get(15, TimeUnit.SECONDS),
                f2.get(15, TimeUnit.SECONDS),
                f3.get(15, TimeUnit.SECONDS),
                f4.get(15, TimeUnit.SECONDS)
        );
        pool.shutdownNow();

        assertEquals(List.of(200, 200, 200, 200), statuses,
                "Concurrent GET profile, GET applications, and POST profile must all return HTTP 200");

        List<StudentProfile> profilesForUser = studentProfileRepository.findAll().stream()
                .filter(p -> p.getUser() != null && student.getId().equals(p.getUser().getId()))
                .toList();
        assertEquals(1, profilesForUser.size(), "Exactly one StudentProfile row must exist for the user");

        mockMvc.perform(get("/api/students/profile")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(profilesForUser.get(0).getId()))
                .andExpect(jsonPath("$.fullName").value("Aarav Mehta"))
                .andExpect(jsonPath("$.department").value("Information Technology"))
                .andExpect(jsonPath("$.cgpa").value("8.9"))
                .andExpect(jsonPath("$.skills").value("Java, Spring Boot, TiDB"));
    }

    @Test
    void databaseBackedInitializer_concurrentCallsReturnSamePersistedProfileId() throws Exception {
        User student = createVerifiedStudent("db_init_lock");

        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Long> initCall = () -> {
            ready.countDown();
            assertTrue(start.await(5, TimeUnit.SECONDS));
            return studentProfileInitializer.getOrCreateProfile(student).getId();
        };

        Future<Long> f1 = pool.submit(initCall);
        Future<Long> f2 = pool.submit(initCall);
        Future<Long> f3 = pool.submit(initCall);
        Future<Long> f4 = pool.submit(initCall);

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        List<Long> ids = List.of(
                f1.get(15, TimeUnit.SECONDS),
                f2.get(15, TimeUnit.SECONDS),
                f3.get(15, TimeUnit.SECONDS),
                f4.get(15, TimeUnit.SECONDS)
        );
        pool.shutdownNow();

        assertNotNull(ids.get(0));
        assertTrue(ids.stream().allMatch(id -> ids.get(0).equals(id)),
                "All concurrent initializer calls must resolve to the same persisted StudentProfile ID");

        long count = studentProfileRepository.findAll().stream()
                .filter(p -> p.getUser() != null && student.getId().equals(p.getUser().getId()))
                .count();
        assertEquals(1L, count, "Database-backed initializer must persist exactly one profile row");
    }

    @Test
    void otherStudentsProfileAndResumeRemainProtected() throws Exception {
        User studentA = createVerifiedStudent("student_a");
        User studentB = createVerifiedStudent("student_b");

        StudentProfile profileA = studentProfileRepository.save(StudentProfile.builder()
                .user(studentA)
                .fullName("Student A Secret")
                .resumeUrl("/uploads/resumes/secret-a.pdf")
                .build());

        String jwtB = jwtUtil.generateToken(AppUserDetails.from(studentB));

        // GET /api/students/profile for B must return B's own profile, never A's
        mockMvc.perform(get("/api/students/profile")
                        .header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(studentB.getEmail()))
                .andExpect(jsonPath("$.fullName").doesNotExist());

        // Student B must remain forbidden from accessing Student A's resume
        mockMvc.perform(get("/api/resumes/student/" + profileA.getId())
                        .header("Authorization", "Bearer " + jwtB))
                .andExpect(status().isForbidden());
    }

    @Test
    void lockingReadFindsExistingProfile_returnsExistingWithoutSavingAndPreservesFields() {
        StudentProfileRepository mockProfileRepo = mock(StudentProfileRepository.class);
        UserRepository mockUserRepo = mock(UserRepository.class);
        StudentProfileInitializer initializer = new StudentProfileInitializer(
                mockProfileRepo,
                mockUserRepo,
                transactionManager
        );

        User user = User.builder().id(77L).email("snapshot@example.com").build();
        StudentProfile committedByPeer = StudentProfile.builder()
                .id(700L)
                .user(user)
                .fullName("Existing Student")
                .department("Computer Engineering")
                .cgpa("9.4")
                .skills("Java, Hibernate")
                .resumeUrl("/uploads/resumes/existing.pdf")
                .build();

        when(mockProfileRepo.findWithUserByUser(user)).thenReturn(Optional.empty());
        when(mockProfileRepo.findByUser(user)).thenReturn(Optional.empty());
        when(mockUserRepo.findByIdForUpdate(77L)).thenReturn(Optional.of(user));
        when(mockProfileRepo.findByUserIdForUpdate(77L)).thenReturn(Optional.of(committedByPeer));

        StudentProfile resolved = initializer.getOrCreateProfile(user);

        assertNotNull(resolved);
        assertEquals(700L, resolved.getId());
        assertEquals("Existing Student", resolved.getFullName());
        assertEquals("Computer Engineering", resolved.getDepartment());
        assertEquals("9.4", resolved.getCgpa());
        assertEquals("Java, Hibernate", resolved.getSkills());
        assertEquals("/uploads/resumes/existing.pdf", resolved.getResumeUrl());

        verify(mockProfileRepo, never()).saveAndFlush(any());
        verify(mockProfileRepo, never()).save(any());

        InOrder inOrder = inOrder(mockUserRepo, mockProfileRepo);
        inOrder.verify(mockUserRepo).findByIdForUpdate(77L);
        inOrder.verify(mockProfileRepo, times(2)).findByUserIdForUpdate(77L);
    }

    @Test
    void noProfileFoundByLockingRead_acquiresParentLockRechecksThenCreatesOnce() {
        StudentProfileRepository mockProfileRepo = mock(StudentProfileRepository.class);
        UserRepository mockUserRepo = mock(UserRepository.class);
        StudentProfileInitializer initializer = new StudentProfileInitializer(
                mockProfileRepo,
                mockUserRepo,
                transactionManager
        );

        User user = User.builder().id(88L).email("newstudent@example.com").build();
        StudentProfile persisted = StudentProfile.builder().id(800L).user(user).build();

        when(mockProfileRepo.findWithUserByUser(user)).thenReturn(Optional.empty());
        when(mockProfileRepo.findByUser(user)).thenReturn(Optional.empty());
        when(mockUserRepo.findByIdForUpdate(88L)).thenReturn(Optional.of(user));
        when(mockUserRepo.findById(88L)).thenReturn(Optional.of(user));
        when(mockProfileRepo.findByUserIdForUpdate(88L))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(persisted));
        when(mockProfileRepo.saveAndFlush(any(StudentProfile.class))).thenReturn(persisted);
        when(mockProfileRepo.findWithUserByUserId(88L)).thenReturn(Optional.of(persisted));

        StudentProfile resolved = initializer.getOrCreateProfile(user);

        assertNotNull(resolved);
        assertEquals(800L, resolved.getId());
        verify(mockProfileRepo, times(1)).saveAndFlush(any(StudentProfile.class));

        InOrder inOrder = inOrder(mockUserRepo, mockProfileRepo);
        inOrder.verify(mockUserRepo).findByIdForUpdate(88L);
        inOrder.verify(mockProfileRepo).findByUserIdForUpdate(88L);
        inOrder.verify(mockProfileRepo).saveAndFlush(any(StudentProfile.class));
        inOrder.verify(mockProfileRepo).findByUserIdForUpdate(88L);
    }

    @Test
    void duplicateKeyFallback_recoversPersistedProfileOnDataIntegrityViolation() {
        StudentProfileRepository mockProfileRepo = mock(StudentProfileRepository.class);
        UserRepository mockUserRepo = mock(UserRepository.class);
        StudentProfileInitializer initializer = new StudentProfileInitializer(
                mockProfileRepo,
                mockUserRepo,
                transactionManager
        );

        User user = User.builder().id(99L).email("race@example.com").build();
        StudentProfile committedByPeer = StudentProfile.builder().id(500L).user(user).build();

        when(mockProfileRepo.findWithUserByUser(user)).thenReturn(Optional.empty());
        when(mockProfileRepo.findByUser(user)).thenReturn(Optional.empty());
        when(mockUserRepo.findByIdForUpdate(99L)).thenReturn(Optional.of(user));
        when(mockUserRepo.findById(99L)).thenReturn(Optional.of(user));
        when(mockProfileRepo.findByUserIdForUpdate(99L))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(committedByPeer));
        when(mockProfileRepo.findWithUserByUserId(99L))
                .thenReturn(Optional.of(committedByPeer));
        when(mockProfileRepo.saveAndFlush(any(StudentProfile.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry for user_id"));

        StudentProfile resolved = initializer.getOrCreateProfile(user);

        assertNotNull(resolved);
        assertEquals(500L, resolved.getId());
        verify(mockProfileRepo, times(1)).saveAndFlush(any(StudentProfile.class));
    }
}
