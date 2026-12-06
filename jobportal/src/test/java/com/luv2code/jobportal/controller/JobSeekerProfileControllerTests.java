package com.luv2code.jobportal.controller;

import com.luv2code.jobportal.entity.Users;
import com.luv2code.jobportal.repository.UsersRepository;
import com.luv2code.jobportal.services.JobSeekerApplyService;
import com.luv2code.jobportal.services.JobSeekerProfileService;
import com.luv2code.jobportal.util.FileDownloadUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JobSeekerProfileControllerTests {

    @Mock
    private JobSeekerProfileService jobSeekerProfileService;

    @Mock
    private UsersRepository usersRepository;

    @Mock
    private JobSeekerApplyService jobSeekerApplyService;

    @Mock
    private FileDownloadUtil fileDownloadUtil;

    private AutoCloseable mocks;
    private JobSeekerProfileController controller;

    @BeforeEach
    void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        controller = new JobSeekerProfileController(
                jobSeekerProfileService,
                usersRepository,
                jobSeekerApplyService,
                fileDownloadUtil
        );
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() throws Exception {
        SecurityContextHolder.clearContext();
        mocks.close();
    }

    @Test
    void jobSeekerDownloadsOwnResume() throws Exception {
        authenticate("seeker@example.test", "Job Seeker");
        Users seeker = users(10);
        when(usersRepository.findByEmail("seeker@example.test")).thenReturn(Optional.of(seeker));
        when(fileDownloadUtil.getFileAsResourse("photos/candidate/10", "resume.pdf"))
                .thenReturn(new ByteArrayResource("resume".getBytes()));

        ResponseEntity<?> response = controller.downloadResume("resume.pdf", "10");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(fileDownloadUtil).getFileAsResourse("photos/candidate/10", "resume.pdf");
        verify(usersRepository).findByEmail("seeker@example.test");
    }

    @Test
    void jobSeekerRequestsAnotherCandidatesResume() throws Exception {
        authenticate("seeker@example.test", "Job Seeker");
        when(usersRepository.findByEmail("seeker@example.test"))
                .thenReturn(Optional.of(users(10)));

        ResponseEntity<?> response = controller.downloadResume("resume.pdf", "11");

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNull(response.getBody());
        verify(fileDownloadUtil, never()).getFileAsResourse(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void recruiterDownloadsCandidateWhoAppliedToRecruiterJob() throws Exception {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = users(20);
        when(usersRepository.findByEmail("recruiter@example.test")).thenReturn(Optional.of(recruiter));
        when(jobSeekerApplyService.recruiterHasCandidateAccess(20, 10)).thenReturn(true);
        when(fileDownloadUtil.getFileAsResourse("photos/candidate/10", "resume.pdf"))
                .thenReturn(new ByteArrayResource("resume".getBytes()));

        ResponseEntity<?> response = controller.downloadResume("resume.pdf", "10");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(jobSeekerApplyService).recruiterHasCandidateAccess(20, 10);
        verify(fileDownloadUtil).getFileAsResourse("photos/candidate/10", "resume.pdf");
    }

    @Test
    void recruiterRequestsCandidateWhoNeverApplied() throws Exception {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = users(20);
        when(usersRepository.findByEmail("recruiter@example.test")).thenReturn(Optional.of(recruiter));
        when(jobSeekerApplyService.recruiterHasCandidateAccess(20, 10)).thenReturn(false);

        ResponseEntity<?> response = controller.downloadResume("resume.pdf", "10");

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNull(response.getBody());
        verify(jobSeekerApplyService).recruiterHasCandidateAccess(20, 10);
        verify(fileDownloadUtil, never()).getFileAsResourse(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void recruiterRequestsCandidateFromAnotherRecruitersJob() throws Exception {
        authenticate("recruiter@example.test", "Recruiter");
        Users recruiter = users(20);
        when(usersRepository.findByEmail("recruiter@example.test")).thenReturn(Optional.of(recruiter));
        when(jobSeekerApplyService.recruiterHasCandidateAccess(20, 10)).thenReturn(false);

        ResponseEntity<?> response = controller.downloadResume("resume.pdf", "10");

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNull(response.getBody());
        verify(fileDownloadUtil, never()).getFileAsResourse(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void unknownRoleRequestsResume() throws Exception {
        authenticate("unknown@example.test", "Unknown");
        when(usersRepository.findByEmail("unknown@example.test"))
                .thenReturn(Optional.of(users(30)));

        ResponseEntity<?> response = controller.downloadResume("resume.pdf", "10");

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNull(response.getBody());
        verify(fileDownloadUtil, never()).getFileAsResourse(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void invalidUserIdReturnsBadRequest() throws Exception {
        authenticate("seeker@example.test", "Job Seeker");

        ResponseEntity<?> response = controller.downloadResume("resume.pdf", "not-a-number");

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNull(response.getBody());
        verify(usersRepository, never()).findByEmail(
                org.mockito.ArgumentMatchers.anyString()
        );
        verify(fileDownloadUtil, never()).getFileAsResourse(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void missingResumeReturnsNotFound() throws Exception {
        authenticate("seeker@example.test", "Job Seeker");
        when(usersRepository.findByEmail("seeker@example.test"))
                .thenReturn(Optional.of(users(10)));
        when(fileDownloadUtil.getFileAsResourse("photos/candidate/10", "missing.pdf"))
                .thenReturn(null);

        ResponseEntity<?> response = controller.downloadResume("missing.pdf", "10");

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals("File not found", response.getBody());
    }

    private void authenticate(String username, String role) {
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                username,
                "credentials",
                List.of(new SimpleGrantedAuthority(role))
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private Users users(int userId) {
        Users users = new Users();
        users.setUserId(userId);
        return users;
    }
}
