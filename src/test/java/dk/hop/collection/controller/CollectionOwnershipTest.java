package dk.hop.collection.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import dk.hop.collection.model.Publication;
import dk.hop.collection.model.PublicationType;
import dk.hop.collection.repository.PublicationRepository;
import dk.hop.collection.service.RegistrationService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ownership-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
@Transactional
class CollectionOwnershipTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private RegistrationService registrationService;
    @Autowired private PublicationRepository publicationRepository;
    @Autowired private EntityManager entityManager;

    private static final String API = "/api/collection";
    private static final String PASSWORD = "ownership-test-password";
    private static final String BOOK = """
            {"title":"Private book","type":"BOOK","isbnEan":"9780306406157"}
            """;
    private Session alice;
    private Session bob;

    private record Session(MockHttpSession session, String header, String token) {
        MockHttpServletRequestBuilder write(MockHttpServletRequestBuilder request) {
            return request.session(session).header(header, token).contentType("application/json");
        }
    }

    @BeforeEach
    void createAccounts() throws Exception {
        registrationService.register("alice", PASSWORD);
        registrationService.register("bob", PASSWORD);
        alice = login("alice");
        bob = login("bob");
    }

    private Session login(String username) throws Exception {
        var page = mvc.perform(get("/login")).andExpect(status().isOk()).andReturn();
        var session = (MockHttpSession) page.getRequest().getSession(false);
        var csrf = (CsrfToken) page.getRequest().getAttribute(CsrfToken.class.getName());
        var login = mvc.perform(post("/login").session(session)
                .param("username", username).param("password", PASSWORD)
                .param(csrf.getParameterName(), csrf.getToken()))
                .andExpect(redirectedUrl("/collection.html")).andReturn();
        session = (MockHttpSession) login.getRequest().getSession(false);
        var result = mvc.perform(get(API + "/csrf").session(session))
                .andExpect(status().isOk()).andReturn();
        var token = mapper.readTree(result.getResponse().getContentAsString());
        return new Session(session, token.get("headerName").asText(), token.get("token").asText());
    }

    private long create(Session owner, String json) throws Exception {
        var result = mvc.perform(owner.write(post(API + "/manual")).content(json))
                .andExpect(status().isCreated()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void removesOnlyOwnedPublicationAndItsCollectionItem() throws Exception {
        long aliceId = create(alice, BOOK);
        create(bob, BOOK);

        var aliceCollection = mvc.perform(get(API).session(alice.session()))
                .andExpect(status().isOk()).andReturn();
        var bobCollection = mvc.perform(get(API).session(bob.session()))
                .andExpect(status().isOk()).andReturn();
        long alicePublicationId = mapper.readTree(aliceCollection.getResponse().getContentAsString())
                .get(0).get("publicationId").asLong();
        long bobPublicationId = mapper.readTree(bobCollection.getResponse().getContentAsString())
                .get(0).get("publicationId").asLong();
        var orphan = publicationRepository.saveAndFlush(new Publication(
                "orphan-keep", "MANUAL", "Unlinked", null, null, null, PublicationType.BOOK));

        mvc.perform(bob.write(delete(API + "/" + aliceId))).andExpect(status().isNotFound());
        assertTrue(publicationRepository.existsById(alicePublicationId));

        mvc.perform(alice.write(delete(API + "/" + aliceId))).andExpect(status().isNoContent());
        entityManager.flush();
        entityManager.clear();

        assertFalse(publicationRepository.existsById(alicePublicationId));
        assertTrue(publicationRepository.existsById(bobPublicationId));
        assertTrue(publicationRepository.existsById(orphan.getId()));
        mvc.perform(get(API).session(alice.session())).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get(API).session(bob.session())).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void collectionSearchAndDuplicatesArePrivate() throws Exception {
        create(alice, BOOK);
        mvc.perform(get(API).session(bob.session())).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get(API).session(bob.session()).param("q","Private book"))
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(bob.write(post(API + "/duplicates")).content(BOOK))
                .andExpect(jsonPath("$", hasSize(0)));

        create(bob, BOOK);
        mvc.perform(alice.write(post(API + "/duplicates")).content(BOOK))
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(bob.write(post(API + "/duplicates")).content(BOOK))
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get(API).session(alice.session())).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get(API).session(bob.session())).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void confirmedEditionCheckIsReadOnlyAndPrivate() throws Exception {
        create(alice, """
                {"title":"Dune","type":"BOOK","isbnEan":"9780441172719","edition":"Paperback"}
                """);
        String candidate = """
                {"title":"Dune","type":"BOOK","isbnEan":"0-441-17271-7","edition":"Different printing"}
                """;
        mvc.perform(alice.write(post(API + "/duplicates")).content(candidate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].codeMatch").value(true))
                .andExpect(jsonPath("$[0].item.edition").value("Paperback"));
        mvc.perform(bob.write(post(API + "/duplicates")).content(candidate))
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(alice.write(post(API + "/duplicates")).content("""
                {"title":"Dune","type":"BOOK","edition":"Hardcover"}
                """)).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].codeMatch").value(false))
                .andExpect(jsonPath("$[0].titleTypeMatch").value(true));
        mvc.perform(alice.write(post(API + "/duplicates")).content("""
                {"title":"Dune","type":"COMIC"}
                """)).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(alice.write(post(API + "/duplicates")).content("""
                {"title":"Dune"}
                """)).andExpect(status().isBadRequest());
        mvc.perform(alice.write(post(API + "/duplicates")).content("""
                {"title":"Dune","type":"BOOK","isbnEan":"9780441172710"}
                """)).andExpect(status().isBadRequest());
        mvc.perform(get(API).session(alice.session())).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get(API).session(bob.session())).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void cannotEditDeleteOrExcludeAnotherUsersItem() throws Exception {
        long id = create(alice, BOOK);
        mvc.perform(bob.write(put(API + "/" + id)).content("""
                {"title":"Changed by Bob","type":"BOOK"}
                """)).andExpect(status().isNotFound());
        mvc.perform(bob.write(delete(API + "/" + id))).andExpect(status().isNotFound());
        mvc.perform(bob.write(post(API + "/duplicates").param("excludeId", Long.toString(id)))
                .content(BOOK)).andExpect(status().isNotFound());
        mvc.perform(get(API).session(alice.session()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Private book"));
    }

    @Test
    void sameBookCanBelongToBothUsersWithoutSharedEdits() throws Exception {
        String book = """
                {"title":"API book","type":"BOOK","authors":"Writer","isbnEan":"9780306406157"}
                """;
        var first = mvc.perform(alice.write(post(API + "/manual")).content(book))
                .andExpect(status().isCreated()).andReturn();
        var second = mvc.perform(bob.write(post(API + "/manual")).content(book))
                .andExpect(status().isCreated()).andReturn();
        var a = mapper.readTree(first.getResponse().getContentAsString());
        var b = mapper.readTree(second.getResponse().getContentAsString());
        assertNotEquals(a.get("publicationId"), b.get("publicationId"));

        mvc.perform(alice.write(put(API + "/" + a.get("id").asLong())).content("""
                {"title":"Alice's edited title","type":"COMIC"}
                """)).andExpect(status().isOk());
        mvc.perform(get(API).session(bob.session()))
                .andExpect(jsonPath("$[0].title").value("API book"))
                .andExpect(jsonPath("$[0].type").value("BOOK"));

        mvc.perform(alice.write(delete(API + "/" + a.get("id").asLong())))
                .andExpect(status().isNoContent());
        mvc.perform(get(API).session(bob.session())).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(bob.write(post(API + "/manual")).content(book)).andExpect(status().isConflict());
    }

    @Test
    void oldDirectApiRegistrationRouteIsNoLongerAvailable() throws Exception {
        mvc.perform(alice.write(post(API)).content("""
                {"externalId":"/works/OL123W","title":"API book","authors":["Writer"]}
                """)).andExpect(status().isMethodNotAllowed());
        mvc.perform(get(API).session(alice.session())).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void legacyOwnerlessRecordsAreNotExposedOrClaimed() throws Exception {
        var publication = publicationRepository.saveAndFlush(new Publication(
                "legacy-key", "MANUAL", "Legacy title", null, null, null, PublicationType.BOOK));
        entityManager.createNativeQuery("""
                INSERT INTO collection_items(publication_id, added_at) VALUES (:id, CURRENT_TIMESTAMP)
                """).setParameter("id", publication.getId()).executeUpdate();
        long itemId = ((Number) entityManager.createNativeQuery("""
                SELECT id FROM collection_items WHERE publication_id = :id
                """).setParameter("id", publication.getId()).getSingleResult()).longValue();

        mvc.perform(get(API).session(alice.session())).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get(API).session(bob.session())).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(alice.write(delete(API + "/" + itemId))).andExpect(status().isNotFound());
        mvc.perform(bob.write(put(API + "/" + itemId)).content(BOOK)).andExpect(status().isNotFound());
    }
}
