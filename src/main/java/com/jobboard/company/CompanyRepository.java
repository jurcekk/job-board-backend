package com.jobboard.company;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    /**
     * SELECT ... FOR UPDATE: locks the company's row until the transaction ends. Used to count and add
     * invitations without two requests of the same company counting at the same time.
     */
    /** A company the public may see: not deleted. */
    Optional<Company> findByAccountIdAndDeletedAtIsNull(Long id);

    boolean existsByAccountIdAndDeletedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Company c where c.accountId = :id")
    Optional<Company> findByIdForUpdate(@Param("id") Long id);
}
