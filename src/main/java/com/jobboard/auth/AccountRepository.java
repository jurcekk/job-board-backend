package com.jobboard.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Database access for accounts. We only write the interface: Spring Data creates the implementation
 * at startup, including save, findById, delete, ... from JpaRepository, and the queries below,
 * which it derives from the method names ("findByEmail" → WHERE email = ?).
 */
public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Can this account still use its tokens? See SecurityConfig.jwtDecoder. */
    boolean existsByIdAndDeletedAtIsNull(Long id);
}
