package com.luv2code.jobportal.controller;

import com.luv2code.jobportal.entity.Users;
import com.luv2code.jobportal.entity.UsersType;
import com.luv2code.jobportal.repository.UsersRepository;
import com.luv2code.jobportal.repository.UsersTypeRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CsrfSecurityIntegrationTests {

    private static final String TEST_EMAIL = "csrf-test@example.test";
    private static final String TEST_PASSWORD = "csrf-test-password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsersRepository usersRepository;

    @Autowired
    private UsersTypeRepository usersTypeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            usersRepository.deleteAll();
            usersTypeRepository.deleteAll();

            UsersType seekerType = new UsersType();
            seekerType.setUserTypeName("Job Seeker");
            entityManager.persist(seekerType);
            entityManager.flush();

            Users user = new Users();
            user.setEmail(TEST_EMAIL);
            user.setPassword(passwordEncoder.encode(TEST_PASSWORD));
            user.setActive(true);
            user.setRegistrationDate(LocalDate.now());
            user.setUserTypeId(seekerType);
            entityManager.persist(user);
            entityManager.flush();
        });
    }

    @Test
    void stateChangingLoginRequestWithoutCsrfIsRejected() throws Exception {
        mockMvc.perform(post("/login")
                        .param("username", TEST_EMAIL)
                        .param("password", TEST_PASSWORD))
                .andExpect(status().isForbidden());
    }

    @Test
    void stateChangingLoginRequestWithInvalidCsrfIsRejected() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/login")
                        .param("username", TEST_EMAIL)
                        .param("password", TEST_PASSWORD)
                        .param("_csrf", "invalid-csrf-token")
                        .session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void validLoginCsrfSucceedsAndCreatesSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        CsrfToken csrf = getCsrfToken(session);

        mockMvc.perform(post("/login")
                        .param("username", TEST_EMAIL)
                        .param("password", TEST_PASSWORD)
                        .param("_csrf", csrf.getToken())
                        .session(session))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/dashboard/"));

        assertNotNull(session.getAttribute("SPRING_SECURITY_CONTEXT"));
    }

    @Test
    void logoutWithoutCsrfIsRejected() throws Exception {
        MockHttpSession session = loginWithCsrf();

        mockMvc.perform(post("/logout").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void logoutWithValidCsrfSucceedsAndInvalidatesSession() throws Exception {
        MockHttpSession session = loginWithCsrf();
        CsrfToken csrf = (CsrfToken) session.getAttribute(
                "org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository.CSRF_TOKEN"
        );
        if (csrf == null) {
            MvcResult loginPage = mockMvc.perform(get("/login").session(session))
                    .andExpect(status().isOk())
                    .andReturn();
            csrf = (CsrfToken) loginPage.getRequest().getAttribute("_csrf");
        }

        mockMvc.perform(post("/logout")
                        .param("_csrf", csrf.getToken())
                        .session(session))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/"));
    }

    private MockHttpSession loginWithCsrf() throws Exception {
        MockHttpSession session = new MockHttpSession();
        CsrfToken csrf = getCsrfToken(session);

        mockMvc.perform(post("/login")
                        .param("username", TEST_EMAIL)
                        .param("password", TEST_PASSWORD)
                        .param("_csrf", csrf.getToken())
                        .session(session))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/dashboard/"));

        return session;
    }

    private CsrfToken getCsrfToken(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(get("/login").session(session))
                .andExpect(status().isOk())
                .andReturn();
        CsrfToken csrf = (CsrfToken) result.getRequest().getAttribute("_csrf");
        assertNotNull(csrf);
        return csrf;
    }
}
