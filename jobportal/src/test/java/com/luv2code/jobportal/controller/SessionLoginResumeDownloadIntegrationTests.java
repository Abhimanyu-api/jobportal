package com.luv2code.jobportal.controller;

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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import jakarta.servlet.http.Cookie;
import jakarta.persistence.EntityManager;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SessionLoginResumeDownloadIntegrationTests {

    private static final String SEEKER_EMAIL = "session-seeker@example.test";
    private static final String SEEKER_PASSWORD = "seekertestpassword";
    private static final String OTHER_SEEKER_EMAIL = "session-other-seeker@example.test";
    private static final String OTHER_SEEKER_PASSWORD = "otherseekertestpassword";
    private static final String RECRUITER_EMAIL = "session-recruiter@example.test";
    private static final String RECRUITER_PASSWORD = "recruitertestpassword";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsersRepository usersRepository;

    @Autowired
    private UsersTypeRepository usersTypeRepository;

    @Autowired
    private JobSeekerProfileRepository jobSeekerProfileRepository;

    @Autowired
    private JobPostActivityRepository jobPostActivityRepository;

    @Autowired
    private JobSeekerApplyRepository jobSeekerApplyRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private int seekerId;
    private int otherSeekerId;
    private int recruiterId;

    @BeforeEach
    void setUp() throws Exception {
        cleanDatabase();

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            UsersType seekerType = usersTypeRepository.save(userType("Job Seeker"));
            UsersType recruiterType = usersTypeRepository.save(userType("Recruiter"));

            Users seeker = usersRepository.save(user(
                    SEEKER_EMAIL,
                    SEEKER_PASSWORD,
                    seekerType
            ));
            seekerId = seeker.getUserId();

            Users otherSeeker = usersRepository.save(user(
                    OTHER_SEEKER_EMAIL,
                    OTHER_SEEKER_PASSWORD,
                    seekerType
            ));
            otherSeekerId = otherSeeker.getUserId();

            Users recruiter = usersRepository.save(user(
                    RECRUITER_EMAIL,
                    RECRUITER_PASSWORD,
                    recruiterType
            ));
            recruiterId = recruiter.getUserId();

            JobSeekerProfile seekerProfile = seekerProfile(seeker, "resume.pdf");
            entityManager.persist(seekerProfile);
            entityManager.flush();

            JobSeekerProfile otherProfile = seekerProfile(otherSeeker, "other-resume.pdf");
            entityManager.persist(otherProfile);
            entityManager.flush();

            JobPostActivity recruiterJob = new JobPostActivity();
            recruiterJob.setPostedById(recruiter);
            recruiterJob.setJobTitle("Recruiter Session Test Job");
            recruiterJob.setJobType("Full-time");
            recruiterJob.setRemote("Remote-Only");
            recruiterJob.setPostedDate(new Date());
            entityManager.persist(recruiterJob);
            entityManager.flush();

            JobSeekerApply application = new JobSeekerApply();
            application.setUserId(seekerProfile);
            application.setJob(recruiterJob);
            application.setApplyDate(new Date());
            application.setCoverLetter("Session test application");
            entityManager.persist(application);
            entityManager.flush();
        });

        createResumeDirectory(seekerId);
        createResumeDirectory(otherSeekerId);
        Files.writeString(
                Path.of("photos/candidate/" + seekerId + "/resume.pdf"),
                "session seeker resume"
        );
        Files.writeString(
                Path.of("photos/candidate/" + seekerId + "/other-resume.pdf"),
                "wrong candidate file"
        );
        Files.writeString(
                Path.of("photos/candidate/" + otherSeekerId + "/other-resume.pdf"),
                "other seeker resume"
        );
    }

    @AfterEach
    void tearDown() throws Exception {
        cleanDatabase();
        deleteResumeDirectory(seekerId);
        deleteResumeDirectory(otherSeekerId);
    }

    @Test
    void validJobSeekerLoginCreatesSessionAndOwnResumeIsAccessible() throws Exception {
        AuthenticatedSession session = loginAndGetSession(SEEKER_EMAIL, SEEKER_PASSWORD);

        mockMvc.perform(get("/job-seeker-profile/downloadResume")
                        .param("fileName", "resume.pdf")
                        .param("userID", Integer.toString(seekerId))
                        .session(session.mockSession)
                        .cookie(session.cookie))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/octet-stream"))
                .andExpect(content().string("session seeker resume"));
    }

    @Test
    void jobSeekerSessionCannotDownloadAnotherCandidateResume() throws Exception {
        AuthenticatedSession session = loginAndGetSession(SEEKER_EMAIL, SEEKER_PASSWORD);

        mockMvc.perform(get("/job-seeker-profile/downloadResume")
                        .param("fileName", "other-resume.pdf")
                        .param("userID", Integer.toString(otherSeekerId))
                        .session(session.mockSession)
                        .cookie(session.cookie))
                .andExpect(status().isForbidden())
                .andExpect(result -> {
                    byte[] body = result.getResponse().getContentAsByteArray();
                    if (body.length != 0) {
                        throw new AssertionError("Unauthorized resume content was returned");
                    }
                });
    }

    @Test
    void recruiterLoginCanDownloadApplicantResume() throws Exception {
        AuthenticatedSession session = loginAndGetSession(RECRUITER_EMAIL, RECRUITER_PASSWORD);

        mockMvc.perform(get("/job-seeker-profile/downloadResume")
                        .param("fileName", "resume.pdf")
                        .param("userID", Integer.toString(seekerId))
                        .session(session.mockSession)
                        .cookie(session.cookie))
                .andExpect(status().isOk())
                .andExpect(content().string("session seeker resume"));
    }

    @Test
    void invalidPasswordDoesNotCreateAuthenticatedSession() throws Exception {
        MockHttpSession mockSession = new MockHttpSession();
        MvcResult loginPage = mockMvc.perform(get("/login").session(mockSession))
                .andExpect(status().isOk())
                .andReturn();
        CsrfToken csrf = (CsrfToken) loginPage.getRequest().getAttribute("_csrf");

        mockMvc.perform(post("/login")
                        .param("username", SEEKER_EMAIL)
                        .param("password", "incorrect-password")
                        .param("_csrf", csrf.getToken())
                        .session(mockSession))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void unauthenticatedResumeRequestRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/job-seeker-profile/downloadResume")
                        .param("fileName", "resume.pdf")
                        .param("userID", Integer.toString(seekerId)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void logoutInvalidatesSession() throws Exception {
        AuthenticatedSession session = loginAndGetSession(SEEKER_EMAIL, SEEKER_PASSWORD);

        mockMvc.perform(post("/logout")
                        .session(session.mockSession)
                        .cookie(session.cookie)
                        .param("_csrf", session.csrfToken))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/"));

        mockMvc.perform(get("/job-seeker-profile/downloadResume")
                        .param("fileName", "resume.pdf")
                        .param("userID", Integer.toString(seekerId))
                        .session(session.mockSession)
                        .cookie(session.cookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    private AuthenticatedSession loginAndGetSession(String username, String password) throws Exception {
        MockHttpSession mockSession = new MockHttpSession();
        MvcResult loginPage = mockMvc.perform(get("/login").session(mockSession))
                .andExpect(status().isOk())
                .andReturn();
        CsrfToken csrf = (CsrfToken) loginPage.getRequest().getAttribute("_csrf");

        MvcResult result = mockMvc.perform(post("/login")
                        .param("username", username)
                        .param("password", password)
                        .param("_csrf", csrf.getToken())
                        .session(mockSession))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/dashboard/"))
                .andReturn();

        assertNotNull(result.getRequest().getSession(false));
        assertNotNull(result.getRequest().getSession(false)
                .getAttribute("SPRING_SECURITY_CONTEXT"));

        MvcResult authenticatedPage = mockMvc.perform(get("/login").session(mockSession))
                .andExpect(status().isOk())
                .andReturn();
        CsrfToken refreshedCsrf = (CsrfToken) authenticatedPage.getRequest()
                .getAttribute("_csrf");
        assertNotNull(refreshedCsrf);

        Cookie sessionCookie = new Cookie("JSESSIONID", mockSession.getId());
        return new AuthenticatedSession(mockSession, sessionCookie, refreshedCsrf.getToken());
    }

    private record AuthenticatedSession(MockHttpSession mockSession, Cookie cookie, String csrfToken) {
    }

    private UsersType userType(String name) {
        UsersType type = new UsersType();
        type.setUserTypeName(name);
        return type;
    }

    private Users user(String email, String plainPassword, UsersType type) {
        Users user = new Users();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(plainPassword));
        user.setActive(true);
        user.setRegistrationDate(LocalDate.now());
        user.setUserTypeId(type);
        return user;
    }

    private JobSeekerProfile seekerProfile(Users user, String resume) {
        JobSeekerProfile profile = new JobSeekerProfile();
        profile.setUserId(user);
        profile.setUserAccountId(user.getUserId());
        profile.setProfilePhoto(resume);
        profile.setResume(resume);
        profile.setSkills(List.of());
        return profile;
    }

    private void cleanDatabase() {
        jobSeekerApplyRepository.deleteAll();
        jobPostActivityRepository.deleteAll();
        jobSeekerProfileRepository.deleteAll();
        usersRepository.deleteAll();
        usersTypeRepository.deleteAll();
    }

    private void createResumeDirectory(int userId) throws Exception {
        Files.createDirectories(Path.of("photos/candidate/" + userId));
    }

    private void deleteResumeDirectory(int userId) throws Exception {
        Path directory = Path.of("photos/candidate/" + userId);
        if (Files.exists(directory)) {
            try (java.util.stream.Stream<Path> files = Files.list(directory)) {
                files.forEach(file -> {
                    try {
                        Files.deleteIfExists(file);
                    } catch (Exception ignored) {
                    }
                });
            }
            Files.deleteIfExists(directory);
        }
    }
}
