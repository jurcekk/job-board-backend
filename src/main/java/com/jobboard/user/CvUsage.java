package com.jobboard.user;

import com.jobboard.file.StoredFile;

/**
 * Answers "is this CV file still needed somewhere else?" — an application keeps the CV it was sent with,
 * so replacing or deleting the current CV must not delete that file.
 * <p>
 * Why an interface? Applications already depend on users (an application belongs to a user). If the CV
 * code called the application code directly, each package would depend on the other. Instead, the user
 * package states what it needs, and the application package provides it (ApplicationCvUsage). Spring
 * finds the one bean that implements the interface and injects it. This is "dependency inversion".
 */
public interface CvUsage {

    boolean isInUse(StoredFile cv);
}
