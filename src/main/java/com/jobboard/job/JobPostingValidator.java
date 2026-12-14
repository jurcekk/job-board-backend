package com.jobboard.job;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class JobPostingValidator implements ConstraintValidator<ValidJobPosting, JobPostingRequest> {

    @Override
    public boolean isValid(JobPostingRequest job, ConstraintValidatorContext context) {
        if (job == null) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        boolean valid = true;

        if (job.workMode() != null && job.workMode() != WorkMode.REMOTE
                && (job.city() == null || job.city().isBlank())) {
            context.buildConstraintViolationWithTemplate("is required for on-site and hybrid jobs")
                    .addPropertyNode("city")
                    .addConstraintViolation();
            valid = false;
        }

        SalaryRequest salary = job.salary();
        if (salary != null && salary.min() != null && salary.max() != null
                && salary.max().compareTo(salary.min()) < 0) {
            // compareTo, not equals: for BigDecimal, 3000 and 3000.00 are "equal" only by compareTo.
            context.buildConstraintViolationWithTemplate("must not be lower than the minimum")
                    .addPropertyNode("salary").addPropertyNode("max")
                    .addConstraintViolation();
            valid = false;
        }
        return valid;
    }
}
