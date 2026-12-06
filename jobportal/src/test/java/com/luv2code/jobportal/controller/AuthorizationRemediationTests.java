package com.luv2code.jobportal.controller;

import com.luv2code.jobportal.entity.JobPostActivity;
import com.luv2code.jobportal.entity.JobSeekerProfile;
import com.luv2code.jobportal.entity.RecruiterProfile;
import com.luv2code.jobportal.entity.Users;
import com.luv2code.jobportal.repository.UsersRepository;
import com.luv2code.jobportal.services.JobPostActivityService;
import com.luv2code.jobportal.services.JobSeekerApplyService;
import com.luv2code.jobportal.services.JobSeekerProfileService;
import com.luv2code.jobportal.services.JobSeekerSaveService;
import com.luv2code.jobportal.services.RecruiterProfileService;
import com.luv2code.jobportal.services.UsersService;
import com.luv2code.jobportal.util.FileDownloadUtil;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthorizationRemediationTests {

    @Mock private UsersService usersService;
    @Mock private JobPostActivityService jobPostActivityService;
    @Mock private JobSeekerApplyService jobSeekerApplyService;
    @Mock private JobSeekerSaveService jobSeekerSaveService;
    @Mock private UsersRepository usersRepository;
    @Mock private JobSeekerProfileService jobSeekerProfileService;
    @Mock private RecruiterProfileService recruiterProfileService;
    @Mock private FileDownloadUtil fileDownloadUtil;
    @Mock private MultipartFile multipartFile;

    private AutoCloseable mocks;
    private JobPostActivityController jobController;
    private JobSeekerApplyController applyController;
    private JobSeekerProfileController seekerProfileController;
    private RecruiterProfileController recruiterProfileController;
    private JobSeekerSaveController saveController;

    @BeforeEach
    void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        jobController = new JobPostActivityController(
                usersService, jobPostActivityService,
                jobSeekerApplyService, jobSeekerSaveService);
        applyController = new JobSeekerApplyController(
                jobPostActivityService, usersService, jobSeekerApplyService,
                jobSeekerSaveService, recruiterProfileService, jobSeekerProfileService);
        seekerProfileController = new JobSeekerProfileController(
                jobSeekerProfileService, usersRepository,
                jobSeekerApplyService, fileDownloadUtil);
        recruiterProfileController = new RecruiterProfileController(
                usersRepository, recruiterProfileService, fileDownloadUtil);
        saveController = new JobSeekerSaveController(
                usersService, jobSeekerProfileService,
                jobPostActivityService, jobSeekerSaveService);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() throws Exception {
        SecurityContextHolder.clearContext();
        mocks.close();
    }

    @Test
    void recruiterCanEditOwnedJob() {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = user(10);
        JobPostActivity job = job(recruiter);
        when(usersService.getCurrentUser()).thenReturn(recruiter);
        when(jobPostActivityService.getOne(100)).thenReturn(job);

        String view = jobController.editJob(100, new ConcurrentModel());

        assertEquals("add-jobs", view);
    }

    @Test
    void recruiterCannotEditAnotherRecruitersJob() {
        authenticate("recruiter@example.test", "Recruiter");
        when(usersService.getCurrentUser()).thenReturn(user(10));
        JobPostActivity job = job(user(20));
        when(jobPostActivityService.getOne(100)).thenReturn(job);

        assertThrows(AccessDeniedException.class,
                () -> jobController.editJob(100, new ConcurrentModel()));
    }

    @Test
    void jobSeekerCannotEditJob() {
        authenticate("seeker@example.test", "Job Seeker");
        when(usersService.getCurrentUser()).thenReturn(user(10));

        assertThrows(AccessDeniedException.class,
                () -> jobController.editJob(100, new ConcurrentModel()));
        verify(jobPostActivityService, never()).getOne(100);
    }

    @Test
    void recruiterCanViewOwnApplicants() {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = user(10);
        RecruiterProfile profile = new RecruiterProfile(recruiter);
        profile.setUserAccountId(10);
        JobPostActivity job = job(recruiter);
        when(jobPostActivityService.getOne(100)).thenReturn(job);
        when(recruiterProfileService.getCurrentRecruiterProfile()).thenReturn(profile);
        when(jobSeekerApplyService.getJobCandidates(job)).thenReturn(List.of());
        when(jobSeekerSaveService.getJobCandidates(job)).thenReturn(List.of());

        String view = applyController.display(100, new ConcurrentModel());

        assertEquals("job-details", view);
    }

    @Test
    void recruiterCannotViewAnotherRecruitersApplicants() {
        authenticate("recruiter@example.test", "Recruiter");
        RecruiterProfile profile = new RecruiterProfile(user(10));
        profile.setUserAccountId(10);
        JobPostActivity job = job(user(20));
        when(jobPostActivityService.getOne(100)).thenReturn(job);
        when(recruiterProfileService.getCurrentRecruiterProfile()).thenReturn(profile);

        assertThrows(AccessDeniedException.class,
                () -> applyController.display(100, new ConcurrentModel()));
    }

    @Test
    void jobSeekerCannotViewApplicantManagementDetails() {
        authenticate("seeker@example.test", "Job Seeker");
        JobPostActivity job = job(user(20));
        when(jobPostActivityService.getOne(100)).thenReturn(job);

        String view = applyController.display(100, new ConcurrentModel());

        assertEquals("job-details", view);
    }

    @Test
    void jobSeekerCanAccessOwnProfile() {
        authenticate("seeker@example.test", "Job Seeker");
        Users current = user(10);
        JobSeekerProfile profile = new JobSeekerProfile(current);
        profile.setUserAccountId(10);
        when(usersRepository.findByEmail("seeker@example.test")).thenReturn(Optional.of(current));
        when(jobSeekerProfileService.getOne(10)).thenReturn(Optional.of(profile));

        String view = seekerProfileController.candidateProfile(10, new ConcurrentModel());

        assertEquals("job-seeker-profile", view);
    }

    @Test
    void jobSeekerCannotAccessAnotherProfile() {
        authenticate("seeker@example.test", "Job Seeker");
        Users current = user(10);
        when(usersRepository.findByEmail("seeker@example.test")).thenReturn(Optional.of(current));
        when(jobSeekerProfileService.getOne(20)).thenReturn(Optional.of(new JobSeekerProfile(user(20))));

        assertThrows(AccessDeniedException.class,
                () -> seekerProfileController.candidateProfile(20, new ConcurrentModel()));
    }

    @Test
    void recruiterCanAccessApplicantProfile() {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = user(10);
        JobSeekerProfile profile = new JobSeekerProfile(user(20));
        profile.setUserAccountId(20);
        when(usersRepository.findByEmail("recruiter@example.test")).thenReturn(Optional.of(recruiter));
        when(jobSeekerProfileService.getOne(20)).thenReturn(Optional.of(profile));
        when(jobSeekerApplyService.recruiterHasCandidateAccess(10, 20)).thenReturn(true);

        String view = seekerProfileController.candidateProfile(20, new ConcurrentModel());

        assertEquals("job-seeker-profile", view);
    }

    @Test
    void wrongRoleCannotSubmitSeekerProfile() {
        authenticate("recruiter@example.test", "Recruiter");
        when(multipartFile.getOriginalFilename()).thenReturn("");

        assertThrows(AccessDeniedException.class,
                () -> seekerProfileController.addNew(
                        new JobSeekerProfile(), multipartFile, multipartFile,
                        new ConcurrentModel(), new RedirectAttributesModelMap()));
    }

    @Test
    void wrongRoleCannotSubmitRecruiterProfile() throws Exception {
        authenticate("seeker@example.test", "Job Seeker");
        when(multipartFile.getOriginalFilename()).thenReturn("");

        assertThrows(AccessDeniedException.class,
                () -> recruiterProfileController.addNew(
                        new RecruiterProfile(), multipartFile, new ConcurrentModel(),
                        new RedirectAttributesModelMap()));
    }

    @Test
    void recruiterCannotApplyForJob() {
        authenticate("recruiter@example.test", "Recruiter");

        assertThrows(AccessDeniedException.class,
                () -> applyController.apply(
                        100,
                        new com.luv2code.jobportal.entity.JobSeekerApply(),
                        new RedirectAttributesModelMap()));
    }

    @Test
    void jobSeekerCanSaveJob() {
        authenticate("seeker@example.test", "Job Seeker");
        Users seeker = user(10);
        JobSeekerProfile profile = new JobSeekerProfile(seeker);
        profile.setUserAccountId(10);
        JobPostActivity job = job(user(20));
        when(usersService.findByEmail("seeker@example.test")).thenReturn(seeker);
        when(jobSeekerProfileService.getOne(10)).thenReturn(Optional.of(profile));
        when(jobPostActivityService.getOne(100)).thenReturn(job);

        String view = saveController.save(100);

        assertEquals("redirect:/dashboard/", view);
    }

    @Test
    void recruiterCannotSaveJob() {
        authenticate("recruiter@example.test", "Recruiter");

        assertThrows(AccessDeniedException.class,
                () -> saveController.save(100));
    }

    @Test
    void recruiterCanCreateJob() {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = user(10);
        when(usersService.getCurrentUser()).thenReturn(recruiter);
        when(jobPostActivityService.addNew(org.mockito.ArgumentMatchers.any(JobPostActivity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        String view = jobController.addNew(new JobPostActivity(), new ConcurrentModel());

        assertEquals("redirect:/dashboard/", view);
    }

    @Test
    void jobSeekerCannotCreateJob() {
        authenticate("seeker@example.test", "Job Seeker");
        when(usersService.getCurrentUser()).thenReturn(user(10));

        assertThrows(AccessDeniedException.class,
                () -> jobController.addNew(new JobPostActivity(), new ConcurrentModel()));
    }

    @Test
    void jobOwnerCanDeleteJob() {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = user(10);
        JobPostActivity job = job(recruiter);
        when(usersService.getCurrentUser()).thenReturn(recruiter);
        when(jobPostActivityService.getOne(100)).thenReturn(job);

        String view = jobController.deleteJob(100, new RedirectAttributesModelMap());

        assertEquals("redirect:/dashboard/", view);
        verify(jobPostActivityService).delete(100);
    }

    @Test
    void recruiterCannotDeleteAnotherRecruitersJob() {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = user(10);
        JobPostActivity job = job(user(20));
        when(usersService.getCurrentUser()).thenReturn(recruiter);
        when(jobPostActivityService.getOne(100)).thenReturn(job);

        assertThrows(AccessDeniedException.class,
                () -> jobController.deleteJob(100, new RedirectAttributesModelMap()));
        verify(jobPostActivityService, never()).delete(100);
    }

    @Test
    void jobSeekerCannotDeleteJob() {
        authenticate("seeker@example.test", "Job Seeker");

        assertThrows(AccessDeniedException.class,
                () -> jobController.deleteJob(100, new RedirectAttributesModelMap()));
    }

    @Test
    void nonexistentJobDeleteReturns404() {
        authenticate("recruiter@example.test", "Recruiter");
        when(usersService.getCurrentUser()).thenReturn(user(10));
        when(jobPostActivityService.getOne(100))
                .thenThrow(new RuntimeException("Job not found"));

        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> jobController.deleteJob(100, new RedirectAttributesModelMap()));
    }

    @Test
    void recruiterCannotAccessCandidateWithoutApplicationRelationship() {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = user(10);
        when(usersRepository.findByEmail("recruiter@example.test")).thenReturn(Optional.of(recruiter));
        when(jobSeekerProfileService.getOne(20)).thenReturn(Optional.of(new JobSeekerProfile(user(20))));
        when(jobSeekerApplyService.recruiterHasCandidateAccess(10, 20)).thenReturn(false);

        assertThrows(AccessDeniedException.class,
                () -> seekerProfileController.candidateProfile(20, new ConcurrentModel()));
    }

    @Test
    void jobSeekerCannotAccessOtherUsersSavedJobs() {
        authenticate("recruiter@example.test", "Recruiter");

        assertThrows(AccessDeniedException.class,
                () -> saveController.savedJobs(new ConcurrentModel()));
    }

    @Test
    void jobSeekerApplicantPageDoesNotExposeApplicantManagementData() {
        authenticate("seeker@example.test", "Job Seeker");
        JobPostActivity job = job(user(20));
        JobSeekerProfile seeker = new JobSeekerProfile(user(10));
        seeker.setUserAccountId(10);
        when(jobPostActivityService.getOne(100)).thenReturn(job);
        when(usersService.getCurrentUserProfile()).thenReturn(seeker);
        ConcurrentModel model = new ConcurrentModel();

        applyController.display(100, model);

        assertEquals(List.of(), model.get("applyList"));
    }

    @Test
    void privateCandidateFileRejectsAnonymousUser() {
        SecurityContextHolder.clearContext();

        ResponseEntity<?> response = seekerProfileController.privateCandidateFile(
                10, "resume.pdf");

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
    }

    @Test
    void jobSeekerCanAccessOwnPrivateFile() throws Exception {
        authenticate("seeker@example.test", "Job Seeker");
        Users seeker = user(10);
        when(usersRepository.findByEmail("seeker@example.test")).thenReturn(Optional.of(seeker));
        when(fileDownloadUtil.getFileAsResourse("photos/candidate/10", "resume.pdf"))
                .thenReturn(new ByteArrayResource("resume".getBytes()));

        ResponseEntity<?> response = seekerProfileController.privateCandidateFile(
                10, "resume.pdf");

        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    void jobSeekerCannotAccessAnotherPrivateFile() throws Exception {
        authenticate("seeker@example.test", "Job Seeker");
        when(usersRepository.findByEmail("seeker@example.test")).thenReturn(Optional.of(user(10)));

        ResponseEntity<?> response = seekerProfileController.privateCandidateFile(
                20, "resume.pdf");

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        verify(fileDownloadUtil, never()).getFileAsResourse(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void recruiterCanAccessApplicantPrivateFile() throws Exception {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = user(10);
        when(usersRepository.findByEmail("recruiter@example.test")).thenReturn(Optional.of(recruiter));
        when(jobSeekerApplyService.recruiterHasCandidateAccess(10, 20)).thenReturn(true);
        when(fileDownloadUtil.getFileAsResourse("photos/candidate/20", "resume.pdf"))
                .thenReturn(new ByteArrayResource("resume".getBytes()));

        ResponseEntity<?> response = seekerProfileController.privateCandidateFile(
                20, "resume.pdf");

        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    void recruiterCannotAccessNonApplicantPrivateFile() {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = user(10);
        when(usersRepository.findByEmail("recruiter@example.test")).thenReturn(Optional.of(recruiter));
        when(jobSeekerApplyService.recruiterHasCandidateAccess(10, 20)).thenReturn(false);

        ResponseEntity<?> response = seekerProfileController.privateCandidateFile(
                20, "resume.pdf");

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    @Test
    void privateCandidateFileMissingReturns404() throws Exception {
        authenticate("seeker@example.test", "Job Seeker");
        when(usersRepository.findByEmail("seeker@example.test")).thenReturn(Optional.of(user(10)));
        when(fileDownloadUtil.getFileAsResourse("photos/candidate/10", "missing.pdf"))
                .thenReturn(null);

        ResponseEntity<?> response = seekerProfileController.privateCandidateFile(
                10, "missing.pdf");

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test
    void privateCandidateFileRejectsTraversalFilename() {
        authenticate("seeker@example.test", "Job Seeker");

        ResponseEntity<?> response = seekerProfileController.privateCandidateFile(
                10, "../resume.pdf");

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void recruiterCanAccessOwnProfilePhoto() throws Exception {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = user(10);
        when(usersRepository.findByEmail("recruiter@example.test"))
                .thenReturn(Optional.of(recruiter));
        when(fileDownloadUtil.getFileAsResourse("photos/recruiter/10", "photo.png"))
                .thenReturn(new ByteArrayResource("photo".getBytes()));

        ResponseEntity<?> response = recruiterProfileController.recruiterPhoto("photo.png");

        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    private void authenticate(String username, String role) {
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                username,
                "credentials",
                List.of(new SimpleGrantedAuthority(role)));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private Users user(int id) {
        Users user = new Users();
        user.setUserId(id);
        user.setEmail("user-" + id + "@example.test");
        return user;
    }

    private JobPostActivity job(Users recruiter) {
        JobPostActivity job = new JobPostActivity();
        job.setJobPostId(100);
        job.setPostedById(recruiter);
        return job;
    }
}
