package com.jobboard.application;

import com.jobboard.common.error.ConflictException;
import com.jobboard.company.Company;
import com.jobboard.file.StoredFile;
import com.jobboard.job.JobPosting;
import com.jobboard.job.JobPostingRepository;
import com.jobboard.user.User;
import com.jobboard.user.UserCvService;
import com.jobboard.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The service alone, with Mockito "mocks" in place of the repositories: stand-ins that return what each
 * test tells them to, and remember how they were called. No Spring, no database. Good for checking
 * decisions ("nothing is saved when...") quickly; the API tests check that it all works together.
 */
@ExtendWith(MockitoExtension.class)
class UserApplicationServiceTests {

    private static final Long USER_ID = 7L;
    private static final Long JOB_ID = 3L;
    private static final Instant NOW = Instant.parse("2026-03-01T10:00:00Z");

    @Mock private JobApplicationRepository applications;
    @Mock private JobPostingRepository jobs;
    @Mock private UserRepository users;
    @Mock private UserCvService cvService;
    @Mock private ApplicationEventPublisher events;

    private final User user = mock(User.class);
    private final JobPosting job = mock(JobPosting.class);
    private final StoredFile cv = mock(StoredFile.class);

    private UserApplicationService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new UserApplicationService(applications, jobs, users, cvService, events, clock);
        when(jobs.findPublic(JOB_ID, LocalDate.of(2026, 3, 1))).thenReturn(Optional.of(job));
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
    }

    @Test
    void withoutACvNothingIsSaved() {
        when(user.getCv()).thenReturn(null);

        assertThatThrownBy(() -> service.apply(USER_ID, JOB_ID, null)).isInstanceOf(ConflictException.class);

        verify(applications, never()).save(any());
    }

    @Test
    void aFirstApplicationIsSavedWithTheCurrentCv() {
        when(user.getCv()).thenReturn(cv);
        when(job.getCompany()).thenReturn(mock(Company.class));
        when(applications.findByJobIdAndUserAccountId(JOB_ID, USER_ID)).thenReturn(Optional.empty());
        when(applications.save(any())).thenAnswer(call -> call.getArgument(0));

        service.apply(USER_ID, JOB_ID, new ApplyRequest("  Hi  "));

        ArgumentCaptor<JobApplication> saved = ArgumentCaptor.forClass(JobApplication.class);
        verify(applications).save(saved.capture());
        assertThat(saved.getValue().getCv()).isSameAs(cv);
        assertThat(saved.getValue().getCoverLetter()).isEqualTo("Hi");
        assertThat(saved.getValue().getAppliedAt()).isEqualTo(NOW);
    }

    @Test
    void reapplyingWithANewCvOffersTheOldOneForDeletion() {
        StoredFile oldCv = mock(StoredFile.class);
        JobApplication withdrawn = new JobApplication(job, user, oldCv, null, NOW.minusSeconds(3600));
        withdrawn.withdraw(NOW.minusSeconds(60));
        when(user.getCv()).thenReturn(cv);
        when(job.getCompany()).thenReturn(mock(Company.class));
        when(applications.findByJobIdAndUserAccountId(JOB_ID, USER_ID)).thenReturn(Optional.of(withdrawn));

        service.apply(USER_ID, JOB_ID, null);

        assertThat(withdrawn.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(withdrawn.getCv()).isSameAs(cv);
        verify(cvService).deleteIfUnused(oldCv); // the service decides whether it's still needed
        verify(applications, never()).save(any()); // the existing row is updated, not a new one saved
    }
}
