package com.jobboard.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WorkExperienceRepository extends JpaRepository<WorkExperience, Long> {

    /** "UserAccountId" walks the path user.accountId: WHERE user_id = ? ORDER BY start_date DESC, id DESC. */
    List<WorkExperience> findAllByUserAccountIdOrderByStartDateDescIdDesc(Long accountId);

    /** Finds the row only if it belongs to this user: the ownership check is part of the query. */
    Optional<WorkExperience> findByIdAndUserAccountId(Long id, Long accountId);

    long countByUserAccountId(Long accountId);
}
