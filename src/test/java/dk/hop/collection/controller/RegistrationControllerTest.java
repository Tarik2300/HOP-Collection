package dk.hop.collection.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import dk.hop.collection.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:registration-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
@Transactional
class RegistrationControllerTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private AppUserRepository userRepository;
    @Autowired private PasswordEncoder encoder;

    private MockHttpSession session;
    private String csrfHeader;
    private String csrfToken;

    @BeforeEach
    void getCsrfToken() throws Exception {
        var result = mvc.perform(get("/api/collection/csrf"))
                .andExpect(status().isOk()).andReturn();
        session = (MockHttpSession) result.getRequest().getSession(false);
        var csrf = mapper.readTree(result.getResponse().getContentAsString());
        csrfHeader = csrf.get("headerName").asText();
        csrfToken = csrf.get("token").asText();
    }

    private MockHttpServletRequestBuilder register(String username, String password) {
        return post("/register").session(session).header(csrfHeader, csrfToken)
                .param("username", username).param("password", password);
    }

    @Test
    void displaysPublicRegistrationFormWithCsrfProtection() throws Exception {
        mvc.perform(get("/register")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Create account")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test
    void registersNormalizedUsernameAndStoresOnlyBCryptHash() throws Exception {
        String password = "test-password-123";
        mvc.perform(register("  NewUser  ", password))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register?created"));

        var user = userRepository.findByUsername("newuser").orElseThrow();
        assertNotEquals(password, user.getPasswordHash());
        assertTrue(encoder.matches(password, user.getPasswordHash()));
        assertFalse(userRepository.existsByUsername("NewUser"));
    }

    @Test
    void rejectsDuplicateUsernameIgnoringCaseAndOuterSpaces() throws Exception {
        mvc.perform(register("newuser", "test-password-123"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(register(" NEWUSER ", "different-password-123"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("already taken")))
                .andExpect(content().string(not(containsString("different-password-123"))));

        assertEquals(1, userRepository.count());
        assertTrue(encoder.matches("test-password-123",
                userRepository.findByUsername("newuser").orElseThrow().getPasswordHash()));
    }

    @Test
    void rejectsInvalidUsernameAndShortPassword() throws Exception {
        mvc.perform(register(" ", "test-password-123"))
                .andExpect(status().isBadRequest());
        mvc.perform(register("newuser", "too-short"))
                .andExpect(status().isBadRequest());
        assertEquals(0, userRepository.count());
    }

    @Test
    void respectsBCryptUtf8ByteLimit() throws Exception {
        mvc.perform(register("valid", "æ".repeat(36)))
                .andExpect(status().is3xxRedirection());
        mvc.perform(register("invalid", "æ".repeat(37)))
                .andExpect(status().isBadRequest());
        assertTrue(userRepository.existsByUsername("valid"));
        assertFalse(userRepository.existsByUsername("invalid"));
    }

    @Test
    void rejectsRegistrationWithoutCsrfToken() throws Exception {
        mvc.perform(post("/register").param("username", "newuser")
                .param("password", "test-password-123"))
                .andExpect(status().isForbidden());
        assertEquals(0, userRepository.count());
    }
}
