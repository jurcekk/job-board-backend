package com.jobboard.talent;

import com.jobboard.common.PageResponse;
import com.jobboard.common.error.NotFoundException;
import com.jobboard.user.User;
import com.jobboard.user.UserHistoryService;
import com.jobboard.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Companies looking for candidates. Only public profiles, always anonymous. */
@Service
public class TalentService {

    /** Newest members first; the id is unique, so the order is stable between pages. */
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("accountId"));

    private final UserRepository users;
    private final UserHistoryService history;

    public TalentService(UserRepository users, UserHistoryService history) {
        this.users = users;
        this.history = history;
    }

    @Transactional(readOnly = true)
    public PageResponse<TalentSummary> search(TalentSearchRequest filters) {
        PageRequest pageable = PageRequest.of(
                filters.page() == null ? 0 : filters.page(),
                filters.size() == null ? TalentSearchRequest.DEFAULT_SIZE : filters.size(),
                NEWEST_FIRST);
        Page<User> page = users.findAll(TalentSpecs.matching(filters), pageable);
        return PageResponse.of(page, TalentSummary::of);
    }

    /** By the random public id, never the account id: the account id would link the profile to the person. */
    @Transactional(readOnly = true)
    public TalentProfile getProfile(UUID publicId) {
        User user = users.findByPublicIdAndProfilePublicTrue(publicId)
                .orElseThrow(() -> new NotFoundException("Profile not found."));
        return TalentProfile.of(user, history.listExperiences(user.getAccountId()),
                history.listEducations(user.getAccountId()));
    }
}
