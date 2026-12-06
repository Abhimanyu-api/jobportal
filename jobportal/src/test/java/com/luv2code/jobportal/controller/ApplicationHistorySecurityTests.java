package com.luv2code.jobportal.controller;

import com.luv2code.jobportal.entity.JobSeekerProfile;
import com.luv2code.jobportal.entity.Users;
import com.luv2code.jobportal.services.JobSeekerApplyService;
import com.luv2code.jobportal.services.JobSeekerProfileService;
import com.luv2code.jobportal.services.UsersService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import com.luv2code.jobportal.entity.JobCompany;
import com.luv2code.jobportal.entity.JobLocation;
import com.luv2code.jobportal.entity.JobPostActivity;
import com.luv2code.jobportal.entity.JobSeekerApply;
import com.luv2code.jobportal.entity.UsersType;
import com.luv2code.jobportal.repository.JobPostActivityRepository;
import com.luv2code.jobportal.repository.JobSeekerApplyRepository;
import com.luv2code.jobportal.repository.JobSeekerProfileRepository;
import com.luv2code.jobportal.repository.UsersRepository;
import com.luv2code.jobportal.repository.UsersTypeRepository;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import java.time.LocalDate;
import java.util.Date;
import org.springframework.beans.factory.annotation.Autowired;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
class ApplicationHistorySecurityTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JobSeekerProfileService jobSeekerProfileService;

    @MockitoBean
    private JobSeekerApplyService jobSeekerApplyService;

    @MockitoBean
    private UsersService usersService;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private UsersTypeRepository usersTypeRepository;

    @Autowired
    private UsersRepository usersRepository;

    @Autowired
    private JobSeekerProfileRepository jobSeekerProfileRepository;

    @Autowired
    private JobPostActivityRepository jobPostActivityRepository;

    @Autowired
    private JobSeekerApplyRepository jobSeekerApplyRepository;

    private Users seekerA;
    private Users seekerB;
    private Users recruiter;

    @BeforeEach
    void setUpDatabase() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jobSeekerApplyRepository.deleteAll();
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

            seekerA = persistUser("history-a@example.test", seekerType);
            seekerB = persistUser("history-b@example.test", seekerType);
            recruiter = persistUser("history-recruiter@example.test", recruiterType);

            JobLocation locationA = new JobLocation();
            locationA.setCity("Austin");
            locationA.setState("Texas");
            locationA.setCountry("USA");
            entityManager.persist(locationA);

            JobLocation locationB = new JobLocation();
            locationB.setCity("Seattle");
            locationB.setState("Washington");
            locationB.setCountry("USA");
            entityManager.persist(locationB);

            JobCompany companyA = new JobCompany();
            companyA.setName("Candidate A Company");
            entityManager.persist(companyA);

            JobCompany companyB = new JobCompany();
            companyB.setName("Candidate B Company");
            entityManager.persist(companyB);

            JobPostActivity jobA = job(recruiter, "Candidate A Job", locationA, companyA);
            JobPostActivity jobB = job(recruiter, "Candidate B Job", locationB, companyB);
            entityManager.persist(jobA);
            entityManager.persist(jobB);
            entityManager.flush();

            JobSeekerProfile profileA = jobSeekerProfileRepository.findById(seekerA.getUserId()).orElseThrow();
            JobSeekerProfile profileB = jobSeekerProfileRepository.findById(seekerB.getUserId()).orElseThrow();
            persistApplication(profileA, jobA, new Date(2_000L));
            persistApplication(profileB, jobB, new Date(3_000L));
        });
    }

    @AfterEach
    void cleanDatabase() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jobSeekerApplyRepository.deleteAll();
            jobPostActivityRepository.deleteAll();
            jobSeekerProfileRepository.deleteAll();
            usersRepository.deleteAll();
            usersTypeRepository.deleteAll();
        });
    }

    @Test
    void anonymousHistoryRequestRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/applications/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void recruiterCannotAccessApplicationHistory() throws Exception {
        mockMvc.perform(get("/applications/")
                        .with(user("recruiter@example.test")
                                .authorities(new SimpleGrantedAuthority("Recruiter"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void jobSeekerHistoryUsesAuthenticatedProfileWithoutCandidateParameter() throws Exception {
        Users currentUser = new Users();
        currentUser.setUserId(10);
        currentUser.setEmail("seeker@example.test");
        JobSeekerProfile profile = new JobSeekerProfile(currentUser);
        profile.setUserAccountId(10);

        when(jobSeekerProfileService.getCurrentSeekerProfile()).thenReturn(profile);
        when(usersService.getCurrentUserProfile()).thenReturn(profile);
        when(jobSeekerApplyService.getApplicationHistory(profile)).thenReturn(List.of());

        mockMvc.perform(get("/applications/")
                        .with(user("seeker@example.test")
                                .authorities(new SimpleGrantedAuthority("Job Seeker"))))
                .andExpect(status().isOk())
                .andExpect(view().name("application-history"));

        verify(jobSeekerApplyService).getApplicationHistory(profile);
    }

    @Test
    void candidateIdQueryParameterDoesNotChangeHistoryProfile() throws Exception {
        Users currentUser = new Users();
        currentUser.setUserId(10);
        JobSeekerProfile profile = new JobSeekerProfile(currentUser);
        profile.setUserAccountId(10);

        when(jobSeekerProfileService.getCurrentSeekerProfile()).thenReturn(profile);
        when(usersService.getCurrentUserProfile()).thenReturn(profile);
        when(jobSeekerApplyService.getApplicationHistory(profile)).thenReturn(List.of());

        mockMvc.perform(get("/applications/")
                        .param("candidateId", "999")
                        .with(user("seeker@example.test")
                                .authorities(new SimpleGrantedAuthority("Job Seeker"))))
                .andExpect(status().isOk())
                .andExpect(view().name("application-history"));

        verify(jobSeekerApplyService).getApplicationHistory(profile);
    }

    @Test
    void databaseBackedJobSeekerHistoryShowsOnlyOwnApplicationAndRenderingFields() throws Exception {
        JobSeekerProfile profileA =
                jobSeekerProfileRepository.findById(seekerA.getUserId()).orElseThrow();
        when(jobSeekerProfileService.getCurrentSeekerProfile()).thenReturn(profileA);
        when(usersService.getCurrentUserProfile()).thenReturn(profileA);

        mockMvc.perform(get("/applications/")
                        .with(user("history-a@example.test")
                                .authorities(new SimpleGrantedAuthority("Job Seeker"))))
                .andExpect(status().isOk())
                .andExpect(view().name("application-history"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Candidate A Job")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Candidate A Company")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Austin")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Texas")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/job-details-apply/")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Candidate B Job"))));
    }

    @Test
    void databaseBackedEmptyHistoryShowsEmptyState() throws Exception {
        Users emptySeeker = new TransactionTemplate(transactionManager).execute(status -> {
            UsersType seekerType = usersTypeRepository.findAll().stream()
                    .filter(type -> "Job Seeker".equals(type.getUserTypeName()))
                    .findFirst()
                    .orElseThrow();
            return persistUser("history-empty@example.test", seekerType);
        });

        JobSeekerProfile emptyProfile =
                jobSeekerProfileRepository.findById(emptySeeker.getUserId()).orElseThrow();
        when(jobSeekerProfileService.getCurrentSeekerProfile()).thenReturn(emptyProfile);
        when(usersService.getCurrentUserProfile()).thenReturn(emptyProfile);

        mockMvc.perform(get("/applications/")
                        .with(user("history-empty@example.test")
                                .authorities(new SimpleGrantedAuthority("Job Seeker"))))
                .andExpect(status().isOk())
                .andExpect(view().name("application-history"))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("No applications yet")));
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
        profile.setProfilePhoto("");
        profile.setSkills(java.util.List.of());
        entityManager.persist(profile);
        entityManager.flush();
        return user;
    }

    private JobPostActivity job(Users recruiter, String title,
                                JobLocation location, JobCompany company) {
        JobPostActivity job = new JobPostActivity();
        job.setPostedById(recruiter);
        job.setJobTitle(title);
        job.setJobType("Full-time");
        job.setRemote("Remote-Only");
        job.setPostedDate(new Date());
        return job;
    }

    private void persistApplication(JobSeekerProfile profile,
                                    JobPostActivity job,
                                    Date applyDate) {
        JobSeekerApply application = new JobSeekerApply();
        application.setUserId(profile);
        application.setJob(job);
        application.setApplyDate(applyDate);
        entityManager.persist(application);
        entityManager.flush();
    }
}
