package com.jobboard.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

/** The id type is Long because a user's id is its account id. */
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    /** A profile companies may see: public ones only. */
    Optional<User> findByPublicIdAndProfilePublicTrue(UUID publicId);
}
