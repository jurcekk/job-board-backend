package com.jobboard.talent;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TalentInvitationRepository extends JpaRepository<TalentInvitation, Long> {

    boolean existsByJobIdAndUserAccountId(Long jobId, Long userId);

    Optional<TalentInvitation> findByJobIdAndUserAccountId(Long jobId, Long userId);

    /** How many invitations the company sent since a moment (the start of today). */
    @Query("select count(i) from TalentInvitation i where i.job.company.accountId = :companyId and i.createdAt >= :since")
    long countSentSince(@Param("companyId") Long companyId, @Param("since") Instant since);

    /** The company's invitations, except those for jobs it deleted (they're gone for the company). */
    @EntityGraph(attributePaths = {"job", "user"})
    List<TalentInvitation> findAllByJobCompanyAccountIdAndJobDeletedAtIsNullOrderByCreatedAtDescIdDesc(Long companyId);

    @EntityGraph(attributePaths = {"job", "job.company"})
    List<TalentInvitation> findAllByUserAccountIdOrderByCreatedAtDescIdDesc(Long userId);

    Optional<TalentInvitation> findByIdAndUserAccountId(Long id, Long userId);
}
