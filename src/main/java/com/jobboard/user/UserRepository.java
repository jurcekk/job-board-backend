package com.jobboard.user;

import org.springframework.data.jpa.repository.JpaRepository;

/** The id type is Long because a user's id is its account id. */
public interface UserRepository extends JpaRepository<User, Long> {
}
