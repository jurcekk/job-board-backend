package com.jobboard.user;

import java.time.LocalDate;

public record WorkExperienceResponse(Long id, String jobTitle, String companyName, LocalDate startDate,
                                     LocalDate endDate, String description) {

    static WorkExperienceResponse from(WorkExperience experience) {
        return new WorkExperienceResponse(experience.getId(), experience.getJobTitle(), experience.getCompanyName(),
                experience.getStartDate(), experience.getEndDate(), experience.getDescription());
    }
}
