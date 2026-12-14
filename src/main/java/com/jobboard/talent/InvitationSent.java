package com.jobboard.talent;

/** Everything the invitation email needs, collected inside the transaction (see InvitationMailer). */
record InvitationSent(Long userId, String email, String companyName, Long jobId, String jobTitle, String message) {
}
