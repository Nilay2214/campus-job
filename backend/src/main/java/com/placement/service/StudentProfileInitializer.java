package com.placement.service;

import com.placement.entity.StudentProfile;
import com.placement.entity.User;
import com.placement.repository.StudentProfileRepository;
import com.placement.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

/**
 * Concurrency-safe initializer for {@link StudentProfile}.
 *
 * <p>Serializes first-time empty profile creation per {@code user_id} inside an isolated
 * {@code REQUIRES_NEW} transaction and recovers safely from {@link DataIntegrityViolationException}
 * so parallel dashboard calls (such as {@code GET /api/students/profile} and
 * {@code GET /api/applications}) never return HTTP 409 for a newly registered student.</p>
 */
@Service
public class StudentProfileInitializer {

    private final StudentProfileRepository studentProfileRepository;
    private final UserRepository userRepository;
    private final TransactionTemplate requiresNewTx;

    public StudentProfileInitializer(
            StudentProfileRepository studentProfileRepository,
            UserRepository userRepository,
            PlatformTransactionManager transactionManager
    ) {
        this.studentProfileRepository = studentProfileRepository;
        this.userRepository = userRepository;
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.requiresNewTx = template;
    }

    @Transactional
    public StudentProfile getOrCreateProfile(User user) {
        if (user == null) {
            throw new IllegalArgumentException("User not found");
        }

        // Fast path: unlocked lookup for existing profiles (never overwrites data).
        Optional<StudentProfile> existing = findExisting(user);
        if (existing.isPresent()) {
            return existing.get();
        }

        Long userId = user.getId();
        if (userId == null) {
            StudentProfile empty = new StudentProfile();
            empty.setUser(user);
            return studentProfileRepository.save(empty);
        }

        StudentProfile initialized;
        try {
            initialized = requiresNewTx.execute(status -> {
                // Serialize concurrent profile initialization attempts on the parent user row.
                userRepository.findByIdForUpdate(userId);

                // Use a locking/current read (without joining users) so TiDB REPEATABLE-READ
                // transactions see rows committed by the prior lock holder at for_update_ts
                // rather than reading a stale start_ts snapshot and triggering a duplicate insert.
                Optional<StudentProfile> current = studentProfileRepository.findByUserIdForUpdate(userId);
                if (current.isPresent()) {
                    return current.get();
                }

                User managedUser = userRepository.findById(userId).orElse(user);
                StudentProfile created = new StudentProfile();
                created.setUser(managedUser);
                StudentProfile saved = studentProfileRepository.saveAndFlush(created);
                return studentProfileRepository.findWithUserByUserId(userId).orElse(saved);
            });
        } catch (DataIntegrityViolationException ex) {
            initialized = requiresNewTx.execute(status ->
                    studentProfileRepository.findWithUserByUserId(userId)
                            .orElseThrow(() -> ex)
            );
        }

        final StudentProfile fallback = initialized;
        // Re-read using a locking/current read in the caller's transaction (without joining users)
        // so REPEATABLE-READ snapshots see the freshly committed row without AB-BA deadlocks.
        return studentProfileRepository.findByUserIdForUpdate(userId)
                .or(() -> studentProfileRepository.findWithUserByUserId(userId))
                .orElse(fallback);
    }

    private Optional<StudentProfile> findExisting(User user) {
        return studentProfileRepository.findWithUserByUser(user)
                .or(() -> studentProfileRepository.findByUser(user));
    }
}
