package com.luv2code.jobportal.controller;

import com.luv2code.jobportal.entity.JobCompany;
import com.luv2code.jobportal.entity.JobPostActivity;
import com.luv2code.jobportal.entity.JobSeekerApply;
import com.luv2code.jobportal.entity.JobSeekerProfile;
import com.luv2code.jobportal.entity.Users;
import com.luv2code.jobportal.services.JobPostActivityService;
import com.luv2code.jobportal.services.JobSeekerApplyService;
import com.luv2code.jobportal.services.JobSeekerProfileService;
import com.luv2code.jobportal.services.JobSeekerSaveService;
import com.luv2code.jobportal.services.RecruiterProfileService;
import com.luv2code.jobportal.services.UsersService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.ui.ConcurrentModel;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import org.springframework.web.server.ResponseStatusException;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApplicationHistoryTests {

    @Mock private JobPostActivityService jobPostActivityService;
    @Mock private UsersService usersService;
    @Mock private JobSeekerApplyService jobSeekerApplyService;
    @Mock private JobSeekerSaveService jobSeekerSaveService;
    @Mock private RecruiterProfileService recruiterProfileService;
    @Mock private JobSeekerProfileService jobSeekerProfileService;

    private AutoCloseable mocks;
    private JobSeekerApplyController controller;

    @BeforeEach
    void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        controller = new JobSeekerApplyController(
                jobPostActivityService,
                usersService,
                jobSeekerApplyService,
                jobSeekerSaveService,
                recruiterProfileService,
                jobSeekerProfileService);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() throws Exception {
        SecurityContextHolder.clearContext();
        mocks.close();
    }

    @Test
    void jobSeekerWithMultipleApplicationsSeesOnlyOwnHistory() {
        authenticate("seeker@example.test", "Job Seeker");
        Users currentUser = user(10);
        JobSeekerProfile profile = new JobSeekerProfile(currentUser);
        profile.setUserAccountId(10);

        List<JobSeekerApply> history = List.of(
                application(profile, "Newest Job", 2),
                application(profile, "Older Job", 1));

        when(jobSeekerProfileService.getCurrentSeekerProfile()).thenReturn(profile);
        when(usersService.getCurrentUserProfile()).thenReturn(profile);
        when(jobSeekerApplyService.getApplicationHistory(profile)).thenReturn(history);

        ConcurrentModel model = new ConcurrentModel();
        String view = controller.applicationHistory(model);

        assertEquals("application-history", view);
        assertEquals(history, model.get("applications"));
        verify(jobSeekerApplyService).getApplicationHistory(profile);
    }

    @Test
    void jobSeekerWithNoApplicationsSeesEmptyHistory() {
        authenticate("seeker@example.test", "Job Seeker");
        Users currentUser = user(10);
        JobSeekerProfile profile = new JobSeekerProfile(currentUser);
        profile.setUserAccountId(10);

        when(jobSeekerProfileService.getCurrentSeekerProfile()).thenReturn(profile);
        when(usersService.getCurrentUserProfile()).thenReturn(profile);
        when(jobSeekerApplyService.getApplicationHistory(profile)).thenReturn(List.of());

        ConcurrentModel model = new ConcurrentModel();
        String view = controller.applicationHistory(model);

        assertEquals("application-history", view);
        assertEquals(List.of(), model.get("applications"));
    }

    @Test
    void recruiterCannotAccessApplicationHistory() {
        authenticate("recruiter@example.test", "Recruiter");

        assertThrows(
                org.springframework.security.access.AccessDeniedException.class,
                () -> controller.applicationHistory(new ConcurrentModel()));
    }

    @Test
    void jobSeekerProfileMissingReturnsNotFound() {
        authenticate("seeker@example.test", "Job Seeker");
        when(jobSeekerProfileService.getCurrentSeekerProfile()).thenReturn(null);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.applicationHistory(new ConcurrentModel()));

        assertEquals(404, exception.getStatusCode().value());
        assertEquals("Job Seeker profile not found", exception.getReason());
    }

    @Test
    void existingApplicationSubmissionStillReturnsDashboardRedirect() {
        authenticate("seeker@example.test", "Job Seeker");
        Users seeker = user(10);
        JobSeekerProfile profile = new JobSeekerProfile(seeker);
        profile.setUserAccountId(10);
        JobPostActivity job = new JobPostActivity();
        job.setJobPostId(100);

        when(usersService.findByEmail("seeker@example.test")).thenReturn(seeker);
        when(jobSeekerProfileService.getOne(10)).thenReturn(java.util.Optional.of(profile));
        when(jobPostActivityService.getOne(100)).thenReturn(job);
        when(jobSeekerApplyService.addNew(org.mockito.ArgumentMatchers.any(JobSeekerApply.class)))
                .thenReturn(true);

        String view = controller.apply(
                100,
                new JobSeekerApply(),
                new RedirectAttributesModelMap());

        assertEquals("redirect:/dashboard/", view);
    }

    private JobSeekerApply application(JobSeekerProfile profile, String title, long timeOffset) {
        JobPostActivity job = new JobPostActivity();
        job.setJobPostId((int) timeOffset);
        job.setJobTitle(title);
        JobCompany company = new JobCompany();
        company.setName("Example Company");
        job.setJobCompanyId(company);
        JobSeekerApply application = new JobSeekerApply();
        application.setUserId(profile);
        application.setJob(job);
        application.setApplyDate(new Date(System.currentTimeMillis() - timeOffset));
        return application;
    }

    private void authenticate(String username, String role) {
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                username,
                "credentials",
                java.util.List.of(new SimpleGrantedAuthority(role)));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private Users user(int id) {
        Users user = new Users();
        user.setUserId(id);
        user.setEmail("user-" + id + "@example.test");
        return user;
    }
}
