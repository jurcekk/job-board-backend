package com.jobboard.user;

import com.jobboard.common.Text;
import com.jobboard.common.error.BadRequestException;
import com.jobboard.common.error.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * A user's work experience and education. Every method takes the caller's account id (from the token)
 * and only ever touches that user's rows: someone else's id gives 404, as if the row didn't exist,
 * so nobody can find out which ids belong to other people.
 */
@Service
public class UserHistoryService {

    /** A sanity limit, so one account can't fill the database. */
    static final int MAX_ENTRIES = 50;

    private final UserRepository users;
    private final WorkExperienceRepository experiences;
    private final EducationRepository educations;

    public UserHistoryService(UserRepository users, WorkExperienceRepository experiences,
                              EducationRepository educations) {
        this.users = users;
        this.experiences = experiences;
        this.educations = educations;
    }

    // ---- Work experience ---------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<WorkExperienceResponse> listExperiences(Long accountId) {
        return experiences.findAllByUserAccountIdOrderByStartDateDescIdDesc(accountId).stream()
                .map(WorkExperienceResponse::from)
                .toList();
    }

    @Transactional
    public WorkExperienceResponse addExperience(Long accountId, WorkExperienceRequest request) {
        if (experiences.countByUserAccountId(accountId) >= MAX_ENTRIES) {
            throw new BadRequestException("You can add at most " + MAX_ENTRIES + " work experiences.");
        }
        WorkExperience experience = new WorkExperience(findUser(accountId));
        apply(experience, request);
        return WorkExperienceResponse.from(experiences.save(experience));
    }

    @Transactional
    public WorkExperienceResponse updateExperience(Long accountId, Long id, WorkExperienceRequest request) {
        WorkExperience experience = findExperience(accountId, id);
        apply(experience, request);
        return WorkExperienceResponse.from(experience);
    }

    @Transactional
    public void deleteExperience(Long accountId, Long id) {
        experiences.delete(findExperience(accountId, id));
    }

    // ---- Education ---------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<EducationResponse> listEducations(Long accountId) {
        return educations.findAllByUserAccountIdOrderByStartDateDescIdDesc(accountId).stream()
                .map(EducationResponse::from)
                .toList();
    }

    @Transactional
    public EducationResponse addEducation(Long accountId, EducationRequest request) {
        if (educations.countByUserAccountId(accountId) >= MAX_ENTRIES) {
            throw new BadRequestException("You can add at most " + MAX_ENTRIES + " educations.");
        }
        Education education = new Education(findUser(accountId));
        apply(education, request);
        return EducationResponse.from(educations.save(education));
    }

    @Transactional
    public EducationResponse updateEducation(Long accountId, Long id, EducationRequest request) {
        Education education = findEducation(accountId, id);
        apply(education, request);
        return EducationResponse.from(education);
    }

    @Transactional
    public void deleteEducation(Long accountId, Long id) {
        educations.delete(findEducation(accountId, id));
    }

    // ---- Helpers -----------------------------------------------------------------------------------

    private static void apply(WorkExperience experience, WorkExperienceRequest request) {
        experience.update(request.jobTitle().strip(), request.companyName().strip(), request.startDate(),
                request.endDate(), Text.trimToNull(request.description()));
    }

    private static void apply(Education education, EducationRequest request) {
        education.update(request.school().strip(), Text.trimToNull(request.degree()),
                Text.trimToNull(request.fieldOfStudy()), request.startDate(), request.endDate());
    }

    private User findUser(Long accountId) {
        return users.findById(accountId).orElseThrow(() -> new NotFoundException("This user no longer exists."));
    }

    private WorkExperience findExperience(Long accountId, Long id) {
        return experiences.findByIdAndUserAccountId(id, accountId)
                .orElseThrow(() -> new NotFoundException("Work experience " + id + " not found."));
    }

    private Education findEducation(Long accountId, Long id) {
        return educations.findByIdAndUserAccountId(id, accountId)
                .orElseThrow(() -> new NotFoundException("Education " + id + " not found."));
    }
}
