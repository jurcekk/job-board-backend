package com.jobboard.user;

import java.time.LocalDate;

public record EducationResponse(Long id, String school, String degree, String fieldOfStudy, LocalDate startDate,
                                LocalDate endDate) {

    static EducationResponse from(Education education) {
        return new EducationResponse(education.getId(), education.getSchool(), education.getDegree(),
                education.getFieldOfStudy(), education.getStartDate(), education.getEndDate());
    }
}
