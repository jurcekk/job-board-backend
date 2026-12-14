package com.jobboard.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EducationRepository extends JpaRepository<Education, Long> {

    List<Education> findAllByUserAccountIdOrderByStartDateDescIdDesc(Long accountId);

    Optional<Education> findByIdAndUserAccountId(Long id, Long accountId);

    long countByUserAccountId(Long accountId);
}
