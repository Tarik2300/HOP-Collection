package dk.hop.collection.controller;

import dk.hop.collection.service.RegistrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:login-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
@Transactional
class LoginControllerTest {

    @Autowired private MockMvc mvc;
    @Autowired private RegistrationService registrationService;

    @BeforeEach
    void createAccount() {
        registrationService.register("loginuser", "login-test-password");
    }

    private MvcResult login(String username, String password) throws Exception {
        var page = mvc.perform(get("/login")).andExpect(status().isOk()).andReturn();
        var session = (MockHttpSession) page.getRequest().getSession(false);
        var csrf = (CsrfToken) page.getRequest().getAttribute(CsrfToken.class.getName());
        return mvc.perform(post("/login").session(session)
                .param("username", username).param("password", password)
                .param(csrf.getParameterName(), csrf.getToken())).andReturn();
    }

    @Test
    void redirectsVisitorsToLoginAndRejectsAnonymousApiRequests() throws Exception {
        mvc.perform(get("/collection.html").accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/login"));
        mvc.perform(get("/api/collection")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/books/search")).andExpect(status().isUnauthorized());
    }

    @Test
    void logsInWithNormalizedUsernameAndKeepsSession() throws Exception {
        var result = login(" LOGINUSER ", "login-test-password");
        assertEquals("/collection.html", result.getResponse().getRedirectedUrl());
        var session = (MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(get("/collection.html").session(session))
                .andExpect(status().isOk()).andExpect(content().string(containsString("My Collection")));
        mvc.perform(get("/api/collection").session(session)).andExpect(status().isOk());
    }

    @Test
    void rejectsWrongPasswordAndUnknownUser() throws Exception {
        for (String username : new String[]{"loginuser", "unknown"}) {
            var result = login(username, "wrong-password");
            assertEquals("/login?error", result.getResponse().getRedirectedUrl());
            var session = (MockHttpSession) result.getRequest().getSession(false);
            mvc.perform(get("/api/collection").session(session)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void rejectsPasswordExceedingBCryptByteLimit() throws Exception {
        registrationService.register("longuser", "æ".repeat(36));
        var result = login("longuser", "æ".repeat(36) + "x");
        assertEquals("/login?error", result.getResponse().getRedirectedUrl());
    }

    @Test
    void logoutRequiresCsrfAndInvalidatesSession() throws Exception {
        var result = login("loginuser", "login-test-password");
        var session = (MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(post("/logout").session(session)).andExpect(status().isForbidden());

        var page = mvc.perform(get("/collection.html").session(session))
                .andExpect(status().isOk()).andReturn();
        var csrf = (CsrfToken) page.getRequest().getAttribute(CsrfToken.class.getName());
        mvc.perform(post("/logout").session(session)
                .param(csrf.getParameterName(), csrf.getToken()))
                .andExpect(redirectedUrl("/login?logout"));

        assertTrue(session.isInvalid());
        mvc.perform(get("/api/collection")).andExpect(status().isUnauthorized());
    }
}
