package com.jobboard.application;

import jakarta.validation.constraints.Size;

/** The body of an application. Optional: without a cover letter, the request may have no body at all. */
public record ApplyRequest(@Size(max = 5000) String coverLetter) {
}
