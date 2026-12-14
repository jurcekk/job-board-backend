package com.jobboard.user;

import com.jobboard.common.error.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    /**
     * The response is built inside the transaction: user.getAccount() is LAZY, so the account is
     * loaded only when we ask for its email, and that needs an open database connection.
     */
    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Long accountId) {
        return users.findById(accountId)
                .map(UserProfileResponse::from)
                // Only possible if the account was deleted while its token is still valid.
                .orElseThrow(() -> new NotFoundException("This user no longer exists."));
    }
}
