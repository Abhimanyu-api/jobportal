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
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RealHttpSessionResumeIntegrationTests {

    private static final String CANDIDATE_A_EMAIL = "real-http-candidate-a@example.test";
    private static final String CANDIDATE_A_PASSWORD = "candidate-a-password";
    private static final String CANDIDATE_B_EMAIL = "real-http-candidate-b@example.test";
    private static final String CANDIDATE_B_PASSWORD = "candidate-b-password";
    private static final String RECRUITER_A_EMAIL = "real-http-recruiter-a@example.test";
    private static final String RECRUITER_A_PASSWORD = "recruiter-a-password";

    @LocalServerPort
    private int port;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JobSeekerApplyRepository jobSeekerApplyRepository;

    @Autowired
    private JobPostActivityRepository jobPostActivityRepository;

    @Autowired
    private JobSeekerProfileRepository jobSeekerProfileRepository;

    @Autowired
    private UsersRepository usersRepository;

    @Autowired
    private UsersTypeRepository usersTypeRepository;

    private int candidateAId;
    private int candidateBId;

    @BeforeEach
    void setUp() throws Exception {
        cleanDatabase();

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            UsersType seekerType = new UsersType();
            seekerType.setUserTypeName("Job Seeker");
            entityManager.persist(seekerType);

            UsersType recruiterType = new UsersType();
            recruiterType.setUserTypeName("Recruiter");
            entityManager.persist(recruiterType);

            Users candidateA = candidateUser(
                    CANDIDATE_A_EMAIL,
                    CANDIDATE_A_PASSWORD,
                    seekerType
            );
            Users candidateB = candidateUser(
                    CANDIDATE_B_EMAIL,
                    CANDIDATE_B_PASSWORD,
                    seekerType
            );
            Users recruiterA = candidateUser(
                    RECRUITER_A_EMAIL,
                    RECRUITER_A_PASSWORD,
                    recruiterType
            );

            entityManager.persist(candidateA);
            entityManager.persist(candidateB);
            entityManager.persist(recruiterA);
            entityManager.flush();
            candidateAId = candidateA.getUserId();
            candidateBId = candidateB.getUserId();

            JobSeekerProfile candidateAProfile = jobSeekerProfile(
                    candidateA,
                    "candidate-a-resume.pdf"
            );
            JobSeekerProfile candidateBProfile = jobSeekerProfile(
                    candidateB,
                    "candidate-b-resume.pdf"
            );
            entityManager.persist(candidateAProfile);
            entityManager.persist(candidateBProfile);
            entityManager.flush();

            JobPostActivity recruiterAJob = new JobPostActivity();
            recruiterAJob.setPostedById(recruiterA);
            recruiterAJob.setJobTitle("Real HTTP Recruiter Job");
            recruiterAJob.setJobType("Full-time");
            recruiterAJob.setRemote("Remote-Only");
            recruiterAJob.setPostedDate(new Date());
            entityManager.persist(recruiterAJob);
            entityManager.flush();

            JobSeekerApply application = new JobSeekerApply();
            application.setUserId(candidateAProfile);
            application.setJob(recruiterAJob);
            application.setApplyDate(new Date());
            application.setCoverLetter("Real HTTP test application");
            entityManager.persist(application);
            entityManager.flush();
        });

        createResume(candidateAId, "candidate-a-resume.pdf", "candidate-a-resume-content");
        createResume(candidateBId, "candidate-b-resume.pdf", "candidate-b-resume-content");
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
        deleteResumeDirectory(candidateAId);
        deleteResumeDirectory(candidateBId);
    }

    @Test
    void validJobSeekerLoginIssuesCookieAndOwnResumeIsAccessible() throws Exception {
        LoginSession session = login(CANDIDATE_A_EMAIL, CANDIDATE_A_PASSWORD);

        assertNotNull(session.jsessionId());

        HttpResponse<String> response = getResume(
                session.client(),
                candidateAId,
                "candidate-a-resume.pdf"
        );

        assertEquals(200, response.statusCode());
        assertEquals("candidate-a-resume-content", response.body());
    }

    @Test
    void jobSeekerCannotDownloadAnotherCandidatesResume() throws Exception {
        LoginSession session = login(CANDIDATE_A_EMAIL, CANDIDATE_A_PASSWORD);

        HttpResponse<String> response = getResume(
                session.client(),
                candidateBId,
                "candidate-b-resume.pdf"
        );

        assertEquals(403, response.statusCode());
        assertFalse(response.body().contains("candidate-b-resume-content"));
    }

    @Test
    void recruiterCanDownloadCandidateWhoAppliedToRecruiterJob() throws Exception {
        LoginSession session = login(RECRUITER_A_EMAIL, RECRUITER_A_PASSWORD);

        HttpResponse<String> response = getResume(
                session.client(),
                candidateAId,
                "candidate-a-resume.pdf"
        );

        assertEquals(200, response.statusCode());
        assertEquals("candidate-a-resume-content", response.body());
    }

    @Test
    void recruiterCannotDownloadCandidateWhoDidNotApply() throws Exception {
        LoginSession session = login(RECRUITER_A_EMAIL, RECRUITER_A_PASSWORD);

        HttpResponse<String> response = getResume(
                session.client(),
                candidateBId,
                "candidate-b-resume.pdf"
        );

        assertEquals(403, response.statusCode());
        assertFalse(response.body().contains("candidate-b-resume-content"));
    }

    @Test
    void invalidPasswordDoesNotAuthenticate() throws Exception {
        LoginSession session = loginWithoutAuthentication(
                CANDIDATE_A_EMAIL,
                "incorrect-password"
        );

        HttpResponse<String> response = getResume(
                session.client(),
                candidateAId,
                "candidate-a-resume.pdf"
        );

        assertEquals(302, response.statusCode());
        assertEquals("/login", location(response));
    }

    @Test
    void unauthenticatedResumeRequestRedirectsToLogin() throws Exception {
        HttpClient client = newHttpClient(new CookieManager(
                null,
                CookiePolicy.ACCEPT_ALL
        ));

        HttpResponse<String> response = getResume(
                client,
                candidateAId,
                "candidate-a-resume.pdf"
        );

        assertEquals(302, response.statusCode());
        assertEquals("/login", location(response));
    }

    @Test
    void jobSeekerCanAccessOwnPrivateFileThroughHttp() throws Exception {
        LoginSession session = login(CANDIDATE_A_EMAIL, CANDIDATE_A_PASSWORD);

        HttpResponse<String> response = getPrivateCandidateFile(
                session.client(),
                candidateAId,
                "candidate-a-resume.pdf");

        assertEquals(200, response.statusCode());
        assertEquals("candidate-a-resume-content", response.body());
    }

    @Test
    void jobSeekerCannotAccessAnotherCandidatesPrivateFileThroughHttp() throws Exception {
        LoginSession session = login(CANDIDATE_A_EMAIL, CANDIDATE_A_PASSWORD);

        HttpResponse<String> response = getPrivateCandidateFile(
                session.client(),
                candidateBId,
                "candidate-b-resume.pdf");

        assertEquals(403, response.statusCode());
        assertFalse(response.body().contains("candidate-b-resume-content"));
    }

    @Test
    void recruiterCanAccessApplicantPrivateFileThroughHttp() throws Exception {
        LoginSession session = login(RECRUITER_A_EMAIL, RECRUITER_A_PASSWORD);

        HttpResponse<String> response = getPrivateCandidateFile(
                session.client(),
                candidateAId,
                "candidate-a-resume.pdf");

        assertEquals(200, response.statusCode());
        assertEquals("candidate-a-resume-content", response.body());
    }

    @Test
    void recruiterCannotAccessNonApplicantPrivateFileThroughHttp() throws Exception {
        LoginSession session = login(RECRUITER_A_EMAIL, RECRUITER_A_PASSWORD);

        HttpResponse<String> response = getPrivateCandidateFile(
                session.client(),
                candidateBId,
                "candidate-b-resume.pdf");

        assertEquals(403, response.statusCode());
        assertFalse(response.body().contains("candidate-b-resume-content"));
    }

    @Test
    void privateFileMissingReturns404ThroughHttp() throws Exception {
        LoginSession session = login(CANDIDATE_A_EMAIL, CANDIDATE_A_PASSWORD);

        HttpResponse<String> response = getPrivateCandidateFile(
                session.client(),
                candidateAId,
                "missing.pdf");

        assertEquals(404, response.statusCode());
    }

    @Test
    void privateFileTraversalFilenameReturns400ThroughHttp() throws Exception {
        LoginSession session = login(CANDIDATE_A_EMAIL, CANDIDATE_A_PASSWORD);

        HttpResponse<String> response = getPrivateCandidateFile(
                session.client(),
                candidateAId,
                "../candidate-b-resume.pdf");

        assertEquals(400, response.statusCode());
    }

    @Test
    void anonymousPrivateFileRequestRedirectsToLogin() throws Exception {
        HttpClient client = newHttpClient(new CookieManager(
                null,
                CookiePolicy.ACCEPT_ALL));

        HttpResponse<String> response = getPrivateCandidateFile(
                client,
                candidateAId,
                "candidate-a-resume.pdf");

        assertEquals(302, response.statusCode());
        assertEquals("/login", location(response));
    }

    @Test
    void duplicateApplicationRequestKeepsOnlyOneApplication() throws Exception {
        LoginSession session = login(CANDIDATE_A_EMAIL, CANDIDATE_A_PASSWORD);
        JobPostActivity recruiterJob = jobPostActivityRepository
                .findAll()
                .stream()
                .filter(job -> job.getJobTitle().equals("Real HTTP Recruiter Job"))
                .findFirst()
                .orElseThrow();

        for (int i = 0; i < 2; i++) {
            String form = "_csrf=" + URLEncoder.encode(
                    session.csrfToken(),
                    StandardCharsets.UTF_8);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl()
                            + "/job-details/apply/" + recruiterJob.getJobPostId()))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();
            HttpResponse<String> response = session.client().send(
                    request,
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(302, response.statusCode());
        }

        assertEquals(1, jobSeekerApplyRepository.findAll().size());
    }

    @Test
    void logoutInvalidatesSessionAndOldCookieCannotAuthenticate() throws Exception {
        LoginSession session = login(CANDIDATE_A_EMAIL, CANDIDATE_A_PASSWORD);
        String oldJsessionId = session.jsessionId();
        assertNotNull(oldJsessionId);

        HttpRequest logoutRequest = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl() + "/logout"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "_csrf=" + URLEncoder.encode(session.csrfToken(), StandardCharsets.UTF_8)
                ))
                .header("Cookie", "JSESSIONID=" + oldJsessionId)
                .build();
        HttpResponse<String> logoutResponse = session.client().send(
                logoutRequest,
                HttpResponse.BodyHandlers.ofString()
        );

        assertEquals(302, logoutResponse.statusCode());
        assertEquals("/", location(logoutResponse));

        HttpRequest oldSessionRequest = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl()
                        + "/job-seeker-profile/downloadResume"
                        + "?fileName=candidate-a-resume.pdf"
                        + "&userID=" + candidateAId))
                .GET()
                .header("Cookie", "JSESSIONID=" + oldJsessionId)
                .build();
        HttpResponse<String> oldSessionResponse = session.client().send(
                oldSessionRequest,
                HttpResponse.BodyHandlers.ofString()
        );

        assertEquals(302, oldSessionResponse.statusCode());
        assertEquals("/login", location(oldSessionResponse));
    }

    private LoginSession login(String username, String password) throws Exception {
        CookieManager cookieManager = new CookieManager(
                null,
                CookiePolicy.ACCEPT_ALL
        );
        HttpClient client = newHttpClient(cookieManager);

        HttpResponse<String> loginPage = client.send(
                HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl() + "/login"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        String csrfToken = extractCsrfToken(loginPage.body());
        assertNotNull(csrfToken);

        HttpResponse<String> loginResponse = postLogin(
                client,
                username,
                password,
                csrfToken
        );

        assertEquals(302, loginResponse.statusCode());
        assertEquals("/dashboard/", location(loginResponse));

        HttpResponse<String> authenticatedLoginPage = client.send(
                HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl() + "/login"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        String refreshedCsrfToken = extractCsrfToken(authenticatedLoginPage.body());
        assertNotNull(refreshedCsrfToken);

        String jsessionId = cookieManager.getCookieStore().getCookies().stream()
                .filter(cookie -> "JSESSIONID".equals(cookie.getName()))
                .map(cookie -> cookie.getValue())
                .findFirst()
                .orElse(null);
        assertNotNull(jsessionId);

        return new LoginSession(client, jsessionId, refreshedCsrfToken);
    }

    private LoginSession loginWithoutAuthentication(
            String username,
            String password
    ) throws Exception {
        CookieManager cookieManager = new CookieManager(
                null,
                CookiePolicy.ACCEPT_ALL
        );
        HttpClient client = newHttpClient(cookieManager);

        HttpResponse<String> loginPage = client.send(
                HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl() + "/login"))
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        String csrfToken = extractCsrfToken(loginPage.body());
        assertNotNull(csrfToken);

        HttpResponse<String> loginResponse = postLogin(
                client,
                username,
                password,
                csrfToken
        );

        assertEquals(302, loginResponse.statusCode());
        assertTrue(location(loginResponse).startsWith("/login"));

        String jsessionId = cookieManager.getCookieStore().getCookies().stream()
                .filter(cookie -> "JSESSIONID".equals(cookie.getName()))
                .map(cookie -> cookie.getValue())
                .findFirst()
                .orElse(null);

        return new LoginSession(client, jsessionId, csrfToken);
    }

    private HttpResponse<String> postLogin(
            HttpClient client,
            String username,
            String password,
            String csrfToken
    ) throws Exception {
        String form = "username=" + URLEncoder.encode(username, StandardCharsets.UTF_8)
                + "&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8)
                + "&_csrf=" + URLEncoder.encode(csrfToken, StandardCharsets.UTF_8);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl() + "/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();

        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getPrivateCandidateFile(
            HttpClient client,
            int candidateId,
            String fileName
    ) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl()
                        + "/job-seeker-profile/file/" + candidateId
                        + "?fileName=" + URLEncoder.encode(fileName, StandardCharsets.UTF_8)))
                .GET()
                .build();

        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getResume(
            HttpClient client,
            int userId,
            String fileName
    ) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl()
                        + "/job-seeker-profile/downloadResume"
                        + "?fileName=" + URLEncoder.encode(fileName, StandardCharsets.UTF_8)
                        + "&userID=" + userId))
                .GET()
                .build();

        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpClient newHttpClient(CookieManager cookieManager) {
        return HttpClient.newBuilder()
                .cookieHandler(cookieManager)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    private String baseUrl() {
        return "http://localhost:" + port;
    }

    private String location(HttpResponse<String> response) {
        String location = response.headers().firstValue("Location").orElse("");
        if (location.isBlank()) {
            return "";
        }

        URI uri = URI.create(location);
        if (uri.isAbsolute()) {
            String path = uri.getRawPath();
            return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
        }
        return location;
    }

    private String extractCsrfToken(String html) {
        Matcher matcher = Pattern.compile("name=\"([^\"]*csrf[^\"]*)\"[^>]*value=\"([^\"]+)\"")
                .matcher(html);
        if (matcher.find()) {
            return matcher.group(2);
        }

        matcher = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"")
                .matcher(html);
        return matcher.find() ? matcher.group(1) : null;
    }

    private Users candidateUser(
            String email,
            String plainPassword,
            UsersType type
    ) {
        Users user = new Users();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(plainPassword));
        user.setActive(true);
        user.setRegistrationDate(LocalDate.now());
        user.setUserTypeId(type);
        return user;
    }

    private JobSeekerProfile jobSeekerProfile(Users user, String resume) {
        JobSeekerProfile profile = new JobSeekerProfile();
        profile.setUserId(user);
        profile.setUserAccountId(user.getUserId());
        profile.setProfilePhoto(resume);
        profile.setResume(resume);
        profile.setSkills(List.of());
        return profile;
    }

    private void cleanDatabase() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jobSeekerApplyRepository.deleteAll();
            jobPostActivityRepository.deleteAll();
            jobSeekerProfileRepository.deleteAll();
            usersRepository.deleteAll();
            usersTypeRepository.deleteAll();
            entityManager.flush();
        });
    }

    private void createResume(int userId, String fileName, String content) throws Exception {
        Path directory = Path.of("photos/candidate/" + userId);
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(fileName), content);
    }

    private void deleteResumeDirectory(int userId) {
        Path directory = Path.of("photos/candidate/" + userId);
        if (!Files.exists(directory)) {
            return;
        }

        try (java.util.stream.Stream<Path> files = Files.list(directory)) {
            files.forEach(file -> {
                try {
                    Files.deleteIfExists(file);
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }

        try {
            Files.deleteIfExists(directory);
        } catch (Exception ignored) {
        }
    }

    private record LoginSession(HttpClient client, String jsessionId, String csrfToken) {
    }
}
