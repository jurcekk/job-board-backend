package com.jobboard.user;

import com.jobboard.common.Text;
import com.jobboard.common.error.NotFoundException;
import com.jobboard.reference.SkillService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository users;
    private final SkillService skillService;
    private final UserHistoryService history;

    public UserService(UserRepository users, SkillService skillService, UserHistoryService history) {
        this.users = users;
        this.skillService = skillService;
        this.history = history;
    }

    /**
     * The response is built inside the transaction: user.getAccount() and user.getSkills() are LAZY,
     * so they are loaded only when the response asks for them, and that needs an open database connection.
     */
    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Long accountId) {
        return toResponse(find(accountId));
    }

    @Transactional
    public UserProfileResponse updateProfile(Long accountId, UpdateUserProfileRequest request) {
        User user = find(accountId);
        user.updateProfile(
                request.firstName().strip(),
                request.lastName().strip(),
                Text.trimToNull(request.headline()),
                Text.trimToNull(request.bio()),
                Text.trimToNull(request.phone()),
                Text.trimToNull(request.city()),
                Text.countryCode(request.country()),
                request.profilePublic());
        return toResponse(user);
    }

    @Transactional
    public UserProfileResponse replaceSkills(Long accountId, UpdateSkillsRequest request) {
        User user = find(accountId);
        user.replaceSkills(skillService.findOrCreate(request.skills()));
        return toResponse(user);
    }

    private UserProfileResponse toResponse(User user) {
        Long accountId = user.getAccountId();
        return UserProfileResponse.from(user, history.listExperiences(accountId), history.listEducations(accountId));
    }

    private User find(Long accountId) {
        // Only possible if the account was deleted while its token is still valid.
        return users.findById(accountId).orElseThrow(() -> new NotFoundException("This user no longer exists."));
    }
}
