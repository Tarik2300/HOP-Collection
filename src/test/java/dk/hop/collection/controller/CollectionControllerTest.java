package dk.hop.collection.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import dk.hop.collection.service.RegistrationService;
import org.springframework.security.web.csrf.CsrfToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:controller-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
@Transactional
class CollectionControllerTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private RegistrationService registrationService;

    private MockHttpSession session;
    private String csrfHeader;
    private String csrfToken;
    private static final String API = "/api/collection";

    @BeforeEach
    void getCsrfToken() throws Exception {
        registrationService.register("controlleruser", "controller-test-password");
        var loginPage = mvc.perform(get("/login")).andExpect(status().isOk()).andReturn();
        session = (MockHttpSession) loginPage.getRequest().getSession(false);
        var loginCsrf = (CsrfToken) loginPage.getRequest().getAttribute(CsrfToken.class.getName());
        var login = mvc.perform(post("/login").session(session)
                .param("username", "controlleruser").param("password", "controller-test-password")
                .param(loginCsrf.getParameterName(), loginCsrf.getToken()))
                .andExpect(redirectedUrl("/collection.html")).andReturn();
        session = (MockHttpSession) login.getRequest().getSession(false);
        var result = mvc.perform(get(API + "/csrf").session(session))
                .andExpect(status().isOk()).andReturn();
        session = (MockHttpSession) result.getRequest().getSession(false);
        var csrf = mapper.readTree(result.getResponse().getContentAsString());
        csrfHeader = csrf.get("headerName").asText();
        csrfToken = csrf.get("token").asText();
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) {
        return request.session(session).header(csrfHeader, csrfToken)
                .contentType("application/json");
    }

    private long create(String json) throws Exception {
        var result = mvc.perform(withCsrf(post(API + "/manual")).content(json))
                .andExpect(status().isCreated()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void createsReadsUpdatesAndDeletesThroughApi() throws Exception {
        mvc.perform(get(API).session(session)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        long id = create("""
                {"title":"Test book","type":"BOOK"}
                """);
        mvc.perform(get(API).session(session)).andExpect(jsonPath("$[0].id").value((int) id))
                .andExpect(jsonPath("$[0].title").value("Test book"));

        mvc.perform(withCsrf(put(API + "/" + id)).content("""
                {"title":"Updated comic","type":"COMIC","edition":"Second"}
                """)).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated comic"));

        mvc.perform(get(API).session(session).param("q","updated").param("type","COMIC"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].edition").value("Second"));

        mvc.perform(withCsrf(delete(API + "/" + id))).andExpect(status().isNoContent());
        mvc.perform(get(API).session(session)).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void warnsForDifferentEditionsAndAllowsExplicitDuplicate() throws Exception {
        long id = create("""
                {"title":"Same title","type":"BOOK","edition":"First"}
                """);
        String secondEdition = """
                {"title":" SAME  TITLE ","type":"BOOK","edition":"Second"}
                """;
        mvc.perform(withCsrf(post(API + "/duplicates")).content(secondEdition))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].item.edition").value("First"))
                .andExpect(jsonPath("$[0].titleTypeMatch").value(true))
                .andExpect(jsonPath("$[0].codeMatch").value(false));

        mvc.perform(withCsrf(post(API + "/duplicates").param("excludeId", Long.toString(id)))
                .content(secondEdition)).andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(withCsrf(post(API + "/manual").param("confirmDuplicate","true"))
                .content(secondEdition)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.edition").value("Second"));
        mvc.perform(get(API).session(session)).andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void rejectsUnconfirmedDuplicateWithEquivalentIsbn() throws Exception {
        create("""
                {"title":"First title","type":"BOOK","isbnEan":"0-306-40615-2"}
                """);
        String duplicate = """
                {"title":"Another title","type":"COMIC","isbnEan":"978-0-306-40615-7"}
                """;
        mvc.perform(withCsrf(post(API + "/duplicates")).content(duplicate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codeMatch").value(true));
        mvc.perform(withCsrf(post(API + "/manual")).content(duplicate))
                .andExpect(status().isConflict());
        mvc.perform(get(API).session(session)).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void rejectsEditIntoDuplicateAndPreservesOriginal() throws Exception {
        create("""
                {"title":"First title","type":"BOOK"}
                """);
        long id = create("""
                {"title":"Original comic","type":"COMIC"}
                """);
        mvc.perform(withCsrf(put(API + "/" + id)).content("""
                {"title":"First title","type":"BOOK"}
                """)).andExpect(status().isConflict());

        mvc.perform(get(API).session(session).param("q","Original comic"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value((int) id))
                .andExpect(jsonPath("$[0].type").value("COMIC"));
    }

    @Test
    void rejectsWriteWithoutCsrfAndInvalidCode() throws Exception {
        mvc.perform(post(API + "/manual").session(session).contentType("application/json").content("""
                {"title":"Unprotected write","type":"BOOK"}
                """)).andExpect(status().isForbidden());

        mvc.perform(withCsrf(post(API + "/manual")).content("""
                {"title":"Bad ISBN","type":"BOOK","isbnEan":"123"}
                """)).andExpect(status().isBadRequest());
        mvc.perform(get(API).session(session)).andExpect(jsonPath("$", hasSize(0)));
    }
}
