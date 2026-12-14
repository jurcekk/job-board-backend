package com.jobboard.application;

import com.jobboard.common.error.BadRequestException;
import com.jobboard.common.error.ConflictException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The status rules, tested on the entity alone: no Spring, no database, milliseconds to run. The job,
 * user and CV don't matter for these rules, so they're simply null.
 */
class JobApplicationTests {

    private static final Instant DAY_1 = Instant.parse("2026-03-01T10:00:00Z");
    private static final Instant DAY_2 = Instant.parse("2026-03-02T10:00:00Z");

    private final JobApplication application = new JobApplication(null, null, null, "Hello", DAY_1);

    @Test
    void startsAsApplied() {
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(application.getAppliedAt()).isEqualTo(DAY_1);
        assertThat(application.getReviewedAt()).isNull();
    }

    @Test
    void becomesReviewedTheFirstTimeTheCompanyOpensIt() {
        application.markReviewed(DAY_1);
        application.markReviewed(DAY_2);

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.REVIEWED);
        assertThat(application.getReviewedAt()).isEqualTo(DAY_1);
    }

    @Test
    void theCompanyCanSwitchBetweenAcceptedAndRejected() {
        application.decide(ApplicationStatus.ACCEPTED, DAY_1);
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.ACCEPTED);
        assertThat(application.getReviewedAt()).isEqualTo(DAY_1); // deciding counts as reviewing

        application.decide(ApplicationStatus.REJECTED, DAY_2);
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
    }

    @Test
    void theCompanyCanOnlyAcceptOrReject() {
        assertThatThrownBy(() -> application.decide(ApplicationStatus.WITHDRAWN, DAY_1))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> application.decide(ApplicationStatus.APPLIED, DAY_1))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void canBeWithdrawnWhileStillBeingConsidered() {
        application.markReviewed(DAY_1);
        application.withdraw(DAY_2);

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.WITHDRAWN);
        assertThatThrownBy(() -> application.withdraw(DAY_2)).isInstanceOf(ConflictException.class);
    }

    @Test
    void aDecidedApplicationCantBeWithdrawn() {
        application.decide(ApplicationStatus.REJECTED, DAY_1);

        assertThatThrownBy(() -> application.withdraw(DAY_2))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Only an application that is still being considered can be withdrawn.");
    }

    @Test
    void aWithdrawnApplicationCanOnlyBeSentAgainByTheUser() {
        application.markReviewed(DAY_1);
        application.withdraw(DAY_1);

        assertThatThrownBy(() -> application.decide(ApplicationStatus.ACCEPTED, DAY_2))
                .isInstanceOf(ConflictException.class);

        application.reapply(null, "Second try", DAY_2);
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(application.getAppliedAt()).isEqualTo(DAY_2);
        assertThat(application.getReviewedAt()).isNull(); // a fresh application for the company
        assertThat(application.getCoverLetter()).isEqualTo("Second try");
    }

    @Test
    void applyingTwiceIsRefused() {
        assertThatThrownBy(() -> application.reapply(null, null, DAY_2))
                .isInstanceOf(ConflictException.class)
                .hasMessage("You've already applied to this job.");
    }
}
