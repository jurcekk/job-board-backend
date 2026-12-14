package com.jobboard.application;

import com.jobboard.file.StoredFile;
import com.jobboard.user.CvUsage;
import org.springframework.stereotype.Component;

/** The application package's answer to the user package's question (see CvUsage). */
@Component
class ApplicationCvUsage implements CvUsage {

    private final JobApplicationRepository applications;

    ApplicationCvUsage(JobApplicationRepository applications) {
        this.applications = applications;
    }

    @Override
    public boolean isInUse(StoredFile cv) {
        return applications.existsByCv(cv);
    }
}
