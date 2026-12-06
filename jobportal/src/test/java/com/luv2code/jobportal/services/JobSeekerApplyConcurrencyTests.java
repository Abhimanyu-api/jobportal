package com.luv2code.jobportal.services;

import com.luv2code.jobportal.entity.JobPostActivity;
import com.luv2code.jobportal.entity.JobSeekerApply;
import com.luv2code.jobportal.entity.JobSeekerProfile;
import com.luv2code.jobportal.entity.Users;
import com.luv2code.jobportal.entity.UsersType;
import com.luv2code.jobportal.repository.JobPostActivityRepository;
import com.luv2code.jobportal.repository.JobSeekerApplyRepository;
import com.luv2code.jobportal.repository.JobSeekerProfileRepository;
import com.luv2code.jobportal.repository.UsersRepository;
import com.luv2code.jobportal.repository.UsersTypeRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.Date;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class JobSeekerApplyConcurrencyTests {

    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private UsersTypeRepository usersTypeRepository;
    @Autowired private UsersRepository usersRepository;
    @Autowired private JobSeekerProfileRepository jobSeekerProfileRepository;
    @Autowired private JobPostActivityRepository jobPostActivityRepository;
    @Autowired private JobSeekerApplyRepository applicationRepository;
    @Autowired private JobSeekerApplyService applicationService;

    private int candidateId;
    private int jobId;

    @BeforeEach
    void setUp() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            applicationRepository.deleteAll();
            jobPostActivityRepository.deleteAll();
            jobSeekerProfileRepository.deleteAll();
            usersRepository.deleteAll();
            usersTypeRepository.deleteAll();

            UsersType seekerType = new UsersType();
            seekerType.setUserTypeName("Job Seeker");
            entityManager.persist(seekerType);

            UsersType recruiterType = new UsersType();
            recruiterType.setUserTypeName("Recruiter");
            entityManager.persist(recruiterType);
            entityManager.flush();

            Users candidate = new Users();
            candidate.setEmail("concurrent-candidate@example.test");
            candidate.setPassword("test-password");
            candidate.setActive(true);
            candidate.setRegistrationDate(LocalDate.now());
            candidate.setUserTypeId(seekerType);
            entityManager.persist(candidate);
            entityManager.flush();

            Users recruiter = new Users();
            recruiter.setEmail("concurrent-recruiter@example.test");
            recruiter.setPassword("test-password");
            recruiter.setActive(true);
            recruiter.setRegistrationDate(LocalDate.now());
            recruiter.setUserTypeId(recruiterType);
            entityManager.persist(recruiter);
            entityManager.flush();

            candidateId = candidate.getUserId();
            JobSeekerProfile profile = new JobSeekerProfile();
            profile.setUserId(candidate);
            profile.setUserAccountId(candidateId);
            profile.setProfilePhoto("resume.pdf");
            profile.setSkills(java.util.List.of());
            entityManager.persist(profile);
            entityManager.flush();

            JobPostActivity job = new JobPostActivity();
            job.setPostedById(recruiter);
            job.setJobTitle("Concurrent Job");
            job.setJobType("Full-time");
            job.setRemote("Remote-Only");
            job.setPostedDate(new Date());
            entityManager.persist(job);
            entityManager.flush();
            jobId = job.getJobPostId();
        });
    }

    @Test
    void concurrentDuplicateRequestsPersistOnlyOneApplication() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        Future<?> first = executor.submit(() -> {
            try {
                start.await();
                addApplication();
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        });
        Future<?> second = executor.submit(() -> {
            try {
                start.await();
                addApplication();
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        });

        start.countDown();
        first.get();
        second.get();
        executor.shutdown();

        assertEquals(1, applicationRepository.findAll().size());
    }

    private boolean addApplication() {
        Boolean[] result = new Boolean[1];
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            JobSeekerProfile profile = jobSeekerProfileRepository.findById(candidateId).orElseThrow();
            JobPostActivity job = jobPostActivityRepository.findById(jobId).orElseThrow();
            JobSeekerApply application = new JobSeekerApply();
            application.setUserId(profile);
            application.setJob(job);
            application.setApplyDate(new Date());
            result[0] = applicationService.addNew(application);
        });
        return Boolean.TRUE.equals(result[0]);
    }

}
