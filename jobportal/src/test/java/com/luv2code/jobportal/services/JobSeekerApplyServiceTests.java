package com.luv2code.jobportal.services;

import com.luv2code.jobportal.entity.JobPostActivity;
import com.luv2code.jobportal.entity.JobSeekerApply;
import com.luv2code.jobportal.entity.JobSeekerProfile;
import com.luv2code.jobportal.repository.JobSeekerApplyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.dao.DataIntegrityViolationException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class JobSeekerApplyServiceTests {

    @Mock
    private JobSeekerApplyRepository repository;

    private AutoCloseable mocks;
    private JobSeekerApplyService service;

    @BeforeEach
    void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        service = new JobSeekerApplyService(repository);
    }

    @AfterEach
    void tearDown() throws Exception {
        mocks.close();
    }

    @Test
    void firstApplicationSucceeds() {
        JobSeekerApply application = application();
        when(repository.existsByUserIdAndJob(application.getUserId(), application.getJob()))
                .thenReturn(false);

        assertTrue(service.addNew(application));
    }

    @Test
    void sequentialDuplicateIsRejected() {
        JobSeekerApply application = application();
        when(repository.existsByUserIdAndJob(application.getUserId(), application.getJob()))
                .thenReturn(true);

        assertFalse(service.addNew(application));
    }

    @Test
    void uniquenessViolationWithPersistedDuplicateIsDuplicate() {
        JobSeekerApply application = application();
        when(repository.existsByUserIdAndJob(application.getUserId(), application.getJob()))
                .thenReturn(false, true);
        org.mockito.Mockito.doThrow(new DataIntegrityViolationException("duplicate"))
                .when(repository).saveAndFlush(application);

        assertFalse(service.addNew(application));
    }

    @Test
    void uniquenessViolationWithoutDuplicateIsReThrown() {
        JobSeekerApply application = application();
        when(repository.existsByUserIdAndJob(application.getUserId(), application.getJob()))
                .thenReturn(false, false);
        DataIntegrityViolationException failure =
                new DataIntegrityViolationException("unrelated constraint");
        org.mockito.Mockito.doThrow(failure)
                .when(repository).saveAndFlush(application);

        assertThrows(DataIntegrityViolationException.class,
                () -> service.addNew(application));
    }

    @Test
    void unexpectedDatabaseFailureIsReThrown() {
        JobSeekerApply application = application();
        when(repository.existsByUserIdAndJob(application.getUserId(), application.getJob()))
                .thenReturn(false);
        org.mockito.Mockito.doThrow(new IllegalStateException("database unavailable"))
                .when(repository).saveAndFlush(application);

        assertThrows(IllegalStateException.class,
                () -> service.addNew(application));
    }

    private JobSeekerApply application() {
        JobSeekerProfile profile = new JobSeekerProfile();
        profile.setUserAccountId(10);
        JobPostActivity job = new JobPostActivity();
        job.setJobPostId(100);
        JobSeekerApply application = new JobSeekerApply();
        application.setUserId(profile);
        application.setJob(job);
        return application;
    }
}
