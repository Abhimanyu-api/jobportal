package com.luv2code.jobportal.controller;

import com.luv2code.jobportal.entity.Users;
import com.luv2code.jobportal.repository.UsersRepository;
import com.luv2code.jobportal.services.JobSeekerApplyService;
import com.luv2code.jobportal.util.FileDownloadUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.UrlResource;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ResumeDownloadSecurityIntegrationTests {

    private static final String ENDPOINT = "/job-seeker-profile/downloadResume";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UsersRepository usersRepository;

    @MockitoBean
    private JobSeekerApplyService jobSeekerApplyService;

    @MockitoBean
    private FileDownloadUtil fileDownloadUtil;

    @TempDir
    Path tempDirectory;

    @Test
    void unauthenticatedRequestRedirectsToLogin() throws Exception {
        mockMvc.perform(get(ENDPOINT)
                        .param("fileName", "resume.pdf")
                        .param("userID", "10"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        verify(usersRepository, never()).findByEmail(
                org.mockito.ArgumentMatchers.anyString()
        );
        verify(fileDownloadUtil, never()).getFileAsResourse(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void staticPhotosRouteDoesNotServeCandidateFileAnonymously() throws Exception {
        mockMvc.perform(get("/photos/candidate/10/resume.pdf"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void jobSeekerDownloadsOwnResume() throws Exception {
        Users seeker = users(10);
        when(usersRepository.findByEmail("seeker@example.test"))
                .thenReturn(Optional.of(seeker));
        Path ownResume = Files.writeString(
                tempDirectory.resolve("own-resume.pdf"),
                "own-resume-content"
        );
        when(fileDownloadUtil.getFileAsResourse("photos/candidate/10", "resume.pdf"))
                .thenReturn(new UrlResource(ownResume.toUri()));

        mockMvc.perform(get(ENDPOINT)
                        .param("fileName", "resume.pdf")
                        .param("userID", "10")
                        .with(user("seeker@example.test")
                                .authorities(new SimpleGrantedAuthority("Job Seeker"))))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/octet-stream"))
                .andExpect(content().string("own-resume-content"));

        verify(usersRepository).findByEmail("seeker@example.test");
    }

    @Test
    void jobSeekerCannotDownloadAnotherCandidateResume() throws Exception {
        when(usersRepository.findByEmail("seeker@example.test"))
                .thenReturn(Optional.of(users(10)));

        mockMvc.perform(get(ENDPOINT)
                        .param("fileName", "resume.pdf")
                        .param("userID", "11")
                        .with(user("seeker@example.test")
                                .authorities(new SimpleGrantedAuthority("Job Seeker"))))
                .andExpect(status().isForbidden())
                .andExpect(result -> {
                    byte[] body = result.getResponse().getContentAsByteArray();
                    org.junit.jupiter.api.Assertions.assertEquals(0, body.length);
                });

        verify(fileDownloadUtil, never()).getFileAsResourse(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void authorizedRecruiterDownloadsApplicantResume() throws Exception {
        Users recruiter = users(20);
        when(usersRepository.findByEmail("recruiter@example.test"))
                .thenReturn(Optional.of(recruiter));
        when(jobSeekerApplyService.recruiterHasCandidateAccess(20, 10))
                .thenReturn(true);
        Path applicantResume = Files.writeString(
                tempDirectory.resolve("applicant-resume.pdf"),
                "applicant-resume-content"
        );
        when(fileDownloadUtil.getFileAsResourse("photos/candidate/10", "resume.pdf"))
                .thenReturn(new UrlResource(applicantResume.toUri()));

        mockMvc.perform(get(ENDPOINT)
                        .param("fileName", "resume.pdf")
                        .param("userID", "10")
                        .with(user("recruiter@example.test")
                                .authorities(new SimpleGrantedAuthority("Recruiter"))))
                .andExpect(status().isOk())
                .andExpect(content().string("applicant-resume-content"));

        verify(jobSeekerApplyService).recruiterHasCandidateAccess(20, 10);
    }

    @Test
    void recruiterCannotDownloadNonApplicantResume() throws Exception {
        when(usersRepository.findByEmail("recruiter@example.test"))
                .thenReturn(Optional.of(users(20)));
        when(jobSeekerApplyService.recruiterHasCandidateAccess(20, 10))
                .thenReturn(false);

        mockMvc.perform(get(ENDPOINT)
                        .param("fileName", "resume.pdf")
                        .param("userID", "10")
                        .with(user("recruiter@example.test")
                                .authorities(new SimpleGrantedAuthority("Recruiter"))))
                .andExpect(status().isForbidden())
                .andExpect(result -> {
                    byte[] body = result.getResponse().getContentAsByteArray();
                    org.junit.jupiter.api.Assertions.assertEquals(0, body.length);
                });

        verify(fileDownloadUtil, never()).getFileAsResourse(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void unknownRoleIsDenied() throws Exception {
        when(usersRepository.findByEmail("unknown@example.test"))
                .thenReturn(Optional.of(users(30)));

        mockMvc.perform(get(ENDPOINT)
                        .param("fileName", "resume.pdf")
                        .param("userID", "10")
                        .with(user("unknown@example.test")
                                .authorities(new SimpleGrantedAuthority("Unknown"))))
                .andExpect(status().isForbidden())
                .andExpect(result -> {
                    byte[] body = result.getResponse().getContentAsByteArray();
                    org.junit.jupiter.api.Assertions.assertEquals(0, body.length);
                });

        verify(fileDownloadUtil, never()).getFileAsResourse(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    void invalidUserIdReturnsBadRequest() throws Exception {
        mockMvc.perform(get(ENDPOINT)
                        .param("fileName", "resume.pdf")
                        .param("userID", "not-a-number")
                        .with(user("seeker@example.test")
                                .authorities(new SimpleGrantedAuthority("Job Seeker"))))
                .andExpect(status().isBadRequest())
                .andExpect(result -> {
                    byte[] body = result.getResponse().getContentAsByteArray();
                    org.junit.jupiter.api.Assertions.assertEquals(0, body.length);
                });

        verify(usersRepository, never()).findByEmail(
                org.mockito.ArgumentMatchers.anyString()
        );
        verify(fileDownloadUtil, never()).getFileAsResourse(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    private Users users(int userId) {
        Users users = new Users();
        users.setUserId(userId);
        return users;
    }
}
