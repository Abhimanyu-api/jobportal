package com.luv2code.jobportal.repository;

import com.luv2code.jobportal.entity.JobPostActivity;
import com.luv2code.jobportal.entity.JobSeekerApply;
import com.luv2code.jobportal.entity.JobSeekerProfile;
import com.luv2code.jobportal.entity.Users;
import com.luv2code.jobportal.entity.UsersType;
import com.luv2code.jobportal.services.JobSeekerApplyService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@TestPropertySource(locations = "classpath:application.properties")
class JobSeekerApplyRepositoryTests {

    @Autowired
    private JobSeekerApplyRepository repository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void candidateAppliesToRecruiterAJob() {
        Users candidate = persistCandidate("candidate-a@example.test");
        Users recruiterA = persistRecruiter("recruiter-a@example.test");
        JobPostActivity recruiterAJob = persistJob(recruiterA, "Recruiter A Job");
        persistApplication(candidate, recruiterAJob);

        assertTrue(repository.existsByUserId_UserAccountIdAndJob_PostedById_UserId(
                candidate.getUserId(),
                recruiterA.getUserId()
        ));
        assertTrue(new JobSeekerApplyService(repository).recruiterHasCandidateAccess(
                recruiterA.getUserId(),
                candidate.getUserId()
        ));
    }

    @Test
    void recruiterBCannotVerifyCandidateAppliedToRecruiterAJob() {
        Users candidate = persistCandidate("candidate-a@example.test");
        Users recruiterA = persistRecruiter("recruiter-a@example.test");
        Users recruiterB = persistRecruiter("recruiter-b@example.test");
        persistApplication(candidate, persistJob(recruiterA, "Recruiter A Job"));

        assertFalse(repository.existsByUserId_UserAccountIdAndJob_PostedById_UserId(
                candidate.getUserId(),
                recruiterB.getUserId()
        ));
    }

    @Test
    void recruiterACannotVerifyCandidateBAppliedToRecruiterB() {
        Users candidateB = persistCandidate("candidate-b@example.test");
        Users recruiterA = persistRecruiter("recruiter-a@example.test");
        Users recruiterB = persistRecruiter("recruiter-b@example.test");
        persistApplication(candidateB, persistJob(recruiterB, "Recruiter B Job"));

        assertFalse(repository.existsByUserId_UserAccountIdAndJob_PostedById_UserId(
                candidateB.getUserId(),
                recruiterA.getUserId()
        ));
        assertTrue(repository.existsByUserId_UserAccountIdAndJob_PostedById_UserId(
                candidateB.getUserId(),
                recruiterB.getUserId()
        ));
    }

    @Test
    void candidateWithNoApplicationsReturnsFalse() {
        Users candidate = persistCandidate("candidate-without-applications@example.test");
        Users recruiter = persistRecruiter("recruiter@example.test");
        persistJob(recruiter, "Recruiter Job");

        assertFalse(repository.existsByUserId_UserAccountIdAndJob_PostedById_UserId(
                candidate.getUserId(),
                recruiter.getUserId()
        ));
    }

    @Test
    void candidateApplyingToMultipleJobsForSameRecruiterReturnsTrue() {
        Users candidate = persistCandidate("candidate-multiple@example.test");
        Users recruiter = persistRecruiter("recruiter-a@example.test");
        persistApplication(candidate, persistJob(recruiter, "Job One"));
        persistApplication(candidate, persistJob(recruiter, "Job Two"));

        assertTrue(repository.existsByUserId_UserAccountIdAndJob_PostedById_UserId(
                candidate.getUserId(),
                recruiter.getUserId()
        ));
    }

    @Test
    void candidateApplyingToDifferentRecruitersReturnsOnlyOwnRelationships() {
        Users candidate = persistCandidate("candidate-cross-recruiters@example.test");
        Users recruiterA = persistRecruiter("recruiter-a@example.test");
        Users recruiterB = persistRecruiter("recruiter-b@example.test");
        persistApplication(candidate, persistJob(recruiterA, "Recruiter A Job"));
        persistApplication(candidate, persistJob(recruiterB, "Recruiter B Job"));

        assertTrue(repository.existsByUserId_UserAccountIdAndJob_PostedById_UserId(
                candidate.getUserId(),
                recruiterA.getUserId()
        ));
        assertTrue(repository.existsByUserId_UserAccountIdAndJob_PostedById_UserId(
                candidate.getUserId(),
                recruiterB.getUserId()
        ));
    }

    @Test
    void duplicateApplicationIsEnforcedByDatabaseConstraint() {
        Users candidate = persistCandidate("candidate-duplicate@example.test");
        Users recruiter = persistRecruiter("recruiter-duplicate@example.test");
        JobPostActivity job = persistJob(recruiter, "Duplicate Job");
        persistApplication(candidate, job);

        JobSeekerProfile profile = entityManager.find(
                JobSeekerProfile.class,
                candidate.getUserId());
        JobSeekerApply duplicate = new JobSeekerApply();
        duplicate.setUserId(profile);
        duplicate.setJob(job);
        duplicate.setApplyDate(new java.util.Date());

        org.junit.jupiter.api.Assertions.assertThrows(
                Exception.class,
                () -> {
                    repository.saveAndFlush(duplicate);
                });
    }

    @Test
    void applicationHistoryReturnsNewestFirstForAuthenticatedCandidateOnly() {
        Users candidateA = persistCandidate("candidate-history-a@example.test");
        Users candidateB = persistCandidate("candidate-history-b@example.test");
        Users recruiter = persistRecruiter("recruiter-history@example.test");
        JobPostActivity olderJob = persistJob(recruiter, "Older Job");
        JobPostActivity newerJob = persistJob(recruiter, "Newer Job");

        persistApplicationAt(candidateA, olderJob, new java.util.Date(1_000L));
        persistApplicationAt(candidateA, newerJob, new java.util.Date(2_000L));
        persistApplicationAt(candidateB, olderJob, new java.util.Date(3_000L));

        JobSeekerProfile candidateAProfile = entityManager.find(
                JobSeekerProfile.class,
                candidateA.getUserId());

        java.util.List<JobSeekerApply> history =
                repository.findByUserIdOrderByApplyDateDesc(candidateAProfile);

        assertEquals(2, history.size());
        assertEquals("Newer Job", history.get(0).getJob().getJobTitle());
        assertEquals("Older Job", history.get(1).getJob().getJobTitle());
    }

    @Test
    void candidateWithNoApplicationsReturnsEmptyHistory() {
        Users candidate = persistCandidate("candidate-empty-history@example.test");
        persistRecruiter("recruiter-empty-history@example.test");
        JobSeekerProfile profile = entityManager.find(
                JobSeekerProfile.class,
                candidate.getUserId());

        assertTrue(repository.findByUserIdOrderByApplyDateDesc(profile).isEmpty());
    }


    private Users persistCandidate(String email) {
        UsersType candidateType = persistUserType("Job Seeker");
        return persistUser(email, candidateType);
    }

    private Users persistRecruiter(String email) {
        UsersType recruiterType = persistUserType("Recruiter");
        return persistUser(email, recruiterType);
    }

    private UsersType persistUserType(String name) {
        UsersType type = new UsersType();
        type.setUserTypeName(name);
        entityManager.persist(type);
        entityManager.flush();
        return type;
    }

    private Users persistUser(String email, UsersType type) {
        Users user = new Users();
        user.setEmail(email);
        user.setPassword("test-password");
        user.setActive(true);
        user.setRegistrationDate(LocalDate.now());
        user.setUserTypeId(type);
        entityManager.persist(user);
        entityManager.flush();

        JobSeekerProfile profile = new JobSeekerProfile();
        profile.setUserId(user);
        profile.setUserAccountId(user.getUserId());
        profile.setProfilePhoto("resume.pdf");
        profile.setSkills(java.util.List.of());
        entityManager.persist(profile);
        entityManager.flush();
        return user;
    }

    private JobPostActivity persistJob(Users recruiter, String title) {
        JobPostActivity job = new JobPostActivity();
        job.setPostedById(recruiter);
        job.setJobTitle(title);
        job.setJobType("Full-time");
        job.setRemote("Remote-Only");
        job.setPostedDate(new java.util.Date());
        entityManager.persist(job);
        entityManager.flush();
        return job;
    }

    private void persistApplication(Users candidate, JobPostActivity job) {
        persistApplicationAt(candidate, job, new java.util.Date());
    }

    private void persistApplicationAt(Users candidate, JobPostActivity job,
                                     java.util.Date applyDate) {
        JobSeekerProfile profile = entityManager.find(
                JobSeekerProfile.class,
                candidate.getUserId()
        );

        JobSeekerApply application = new JobSeekerApply();
        application.setUserId(profile);
        application.setJob(job);
        application.setApplyDate(applyDate);
        application.setCoverLetter("Test cover letter");
        entityManager.persist(application);
        entityManager.flush();
    }
}
