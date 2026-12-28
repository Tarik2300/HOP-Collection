package dk.hop.collection.service;

import dk.hop.collection.model.CollectionItem;
import dk.hop.collection.model.Publication;
import dk.hop.collection.repository.AppUserRepository;
import dk.hop.collection.dto.ManualPublicationDto;
import dk.hop.collection.model.PublicationType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:collection-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional
class CollectionServiceTest {

    @Autowired
    private CollectionService collectionService;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private AppUserRepository userRepository;

    @BeforeEach
    void createOwner() {
        registrationService.register("serviceuser", "service-test-password");
    }

    @Test
    void registersBookWithoutCodeOrApi() {
        var item = collectionService.addManualPublication("serviceuser", 
                new ManualPublicationDto("  My book  ", PublicationType.BOOK,
                        null, null, null, null, null));

        assertNotNull(item.id());
        assertEquals("My book", item.title());
        assertEquals("MANUAL", item.source());
        assertNull(item.isbnEan());
        assertEquals("BOOK", item.type());
        assertTrue(collectionService.getCollection("serviceuser").stream()
                .anyMatch(saved -> saved.id().equals(item.id())));
    }

    @Test
    void registersComicWithOptionalDetails() {
        var item = collectionService.addManualPublication("serviceuser", 
                new ManualPublicationDto("My comic", PublicationType.COMIC,
                        "Author", "978-0-306-40615-7", "First", "Series", "2"));

        assertEquals("COMIC", item.type());
        assertEquals("Author", item.authors());
        assertEquals("9780306406157", item.isbnEan());
        assertEquals("First", item.edition());
        assertEquals("Series", item.seriesName());
        assertEquals("2", item.seriesNumber());
    }

    @Test
    void rejectsInvalidInput() {
        var invalidTitle = new ManualPublicationDto(" ", PublicationType.BOOK,
                null, null, null, null, null);
        var exception = assertThrows(ResponseStatusException.class,
                () -> collectionService.addManualPublication("serviceuser", invalidTitle));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void rejectsMissingType() {
        var request = new ManualPublicationDto("Book", null,
                null, null, null, null, null);
        assertThrows(ResponseStatusException.class,
                () -> collectionService.addManualPublication("serviceuser", request));
    }

    @Test
    void rejectsInvalidCode() {
        var request = new ManualPublicationDto("Book", PublicationType.BOOK,
                null, "123", null, null, null);
        assertThrows(ResponseStatusException.class,
                () -> collectionService.addManualPublication("serviceuser", request));
    }

    @Test
    void existingApiRegistrationCanStillBeReadEditedAndRemoved() {
        var owner = userRepository.findByUsername("serviceuser").orElseThrow();
        // Simulate a registration already saved by the old API route.
        Publication publication = new Publication(owner.getId() + ":/works/OL123W",
                "OPEN_LIBRARY", "API book", "Author", 2020, null, PublicationType.BOOK);
        publication.setApiWorkId("/works/OL123W");
        entityManager.persist(publication);
        entityManager.persist(new CollectionItem(publication, owner));
        entityManager.flush();
        entityManager.clear();

        var item = collectionService.getCollection("serviceuser").getFirst();
        assertEquals("OPEN_LIBRARY", item.source());
        assertEquals("API book", item.title());
        assertEquals("/works/OL123W", item.externalId());

        collectionService.updatePublication("serviceuser", item.id(),
                new ManualPublicationDto("Updated API book", PublicationType.BOOK,
                        "Author", null, null, null, null));
        entityManager.flush();
        entityManager.clear();
        var updated = collectionService.getCollection("serviceuser").getFirst();
        assertEquals("Updated API book", updated.title());
        assertEquals("/works/OL123W", updated.externalId());

        collectionService.removeBook("serviceuser", item.id());
        assertTrue(collectionService.getCollection("serviceuser").isEmpty());
    }

    @Test
    void manualCopiesCanBeRegisteredSeparately() {
        var request = new ManualPublicationDto("Same title", PublicationType.BOOK,
                null, null, null, null, null);
        var first = collectionService.addManualPublication("serviceuser", request);
        var second = collectionService.addManualPublication("serviceuser", request, true);
        assertNotEquals(first.id(), second.id());
    }

    @Test
    void editsPublicationAndPersistsChanges() {
        var original = collectionService.addManualPublication("serviceuser", 
                new ManualPublicationDto("Original", PublicationType.BOOK,
                        "Author", null, "First", null, null));
        Long id = original.id();

        collectionService.updatePublication("serviceuser", id,
                new ManualPublicationDto("Updated", PublicationType.COMIC,
                        null, "978-0-306-40615-7", null, "New series", "2"));

        entityManager.flush();
        entityManager.clear();

        var updated = collectionService.getCollection("serviceuser").stream()
                .filter(item -> item.id().equals(id)).findFirst().orElseThrow();

        assertEquals("Updated", updated.title());
        assertEquals("COMIC", updated.type());
        assertNull(updated.authors());
        assertNull(updated.edition());
        assertEquals("9780306406157", updated.isbnEan());
        assertEquals("New series", updated.seriesName());
        assertEquals("2", updated.seriesNumber());
        assertNotNull(updated.addedAt());
    }

    @Test
    void rejectsInvalidEditWithoutChangingTitle() {
        var original = collectionService.addManualPublication("serviceuser", 
                new ManualPublicationDto("Original", PublicationType.BOOK,
                        null, null, null, null, null));

        var invalid = new ManualPublicationDto("Changed", PublicationType.COMIC,
                null, "123", null, null, null);

        var exception = assertThrows(ResponseStatusException.class,
                () -> collectionService.updatePublication("serviceuser", original.id(), invalid));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());

        var stored = collectionService.getCollection("serviceuser").stream()
                .filter(item -> item.id().equals(original.id())).findFirst().orElseThrow();
        assertEquals("Original", stored.title());
        assertEquals("BOOK", stored.type());
    }

    @Test
    void removesCollectionItem() {
        var item = collectionService.addManualPublication("serviceuser", 
                new ManualPublicationDto("Remove me", PublicationType.BOOK,
                        null, null, null, null, null));
        collectionService.removeBook("serviceuser", item.id());
        entityManager.flush();
        entityManager.clear();
        assertTrue(collectionService.getCollection("serviceuser").stream()
                .noneMatch(saved -> saved.id().equals(item.id())));
    }

    @Test
    void rejectsEditingUnknownItem() {
        var request = new ManualPublicationDto("Missing", PublicationType.BOOK,
                null, null, null, null, null);
        var exception = assertThrows(ResponseStatusException.class,
                () -> collectionService.updatePublication("serviceuser", -1L, request));
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void searchesTitleAndSeriesIgnoringCase() {
        var book = collectionService.addManualPublication("serviceuser", 
                new ManualPublicationDto("The Dark Forest", PublicationType.BOOK,
                        null, null, null, "Remembrance of Earth's Past", null));
        collectionService.addManualPublication("serviceuser", 
                new ManualPublicationDto("Another title", PublicationType.COMIC,
                        null, null, null, null, null));

        assertEquals(List.of(book.id()), collectionService.getCollection("serviceuser", "  dArK  ", null)
                .stream().map(item -> item.id()).toList());
        assertEquals(List.of(book.id()), collectionService.getCollection("serviceuser", "earth's", null)
                .stream().map(item -> item.id()).toList());
        assertTrue(collectionService.getCollection("serviceuser", "unmatched", null).isEmpty());
    }

    @Test
    void searchesNormalizedAndEquivalentIsbn() {
        var book = collectionService.addManualPublication("serviceuser", 
                new ManualPublicationDto("Book", PublicationType.BOOK,
                        null, "0-306-40615-2", null, null, null));
        collectionService.addManualPublication("serviceuser", 
                new ManualPublicationDto("Comic without code", PublicationType.COMIC,
                        null, null, null, null, null));

        assertEquals(List.of(book.id()), collectionService.getCollection("serviceuser", "978-0-306-40615-7", null)
                .stream().map(item -> item.id()).toList());
        assertEquals(List.of(book.id()), collectionService.getCollection("serviceuser", "0306406152", null)
                .stream().map(item -> item.id()).toList());
        assertTrue(collectionService.getCollection("serviceuser", "9780306406158", null).isEmpty());
    }

    @Test
    void combinesSearchAndTypeFilter() {
        var book = collectionService.addManualPublication("serviceuser", 
                new ManualPublicationDto("Shared title", PublicationType.BOOK,
                        null, null, null, null, null));
        var comic = collectionService.addManualPublication("serviceuser", 
                new ManualPublicationDto("Shared title", PublicationType.COMIC,
                        null, null, null, null, null));

        assertEquals(2, collectionService.getCollection("serviceuser", "shared", null).size());
        assertEquals(List.of(book.id()), collectionService.getCollection("serviceuser", null, PublicationType.BOOK)
                .stream().map(item -> item.id()).toList());
        assertEquals(List.of(comic.id()), collectionService.getCollection("serviceuser", "shared", PublicationType.COMIC)
                .stream().map(item -> item.id()).toList());
        assertEquals(2, collectionService.getCollection("serviceuser", " ", null).size());
        assertTrue(collectionService.getCollection("serviceuser", "missing", PublicationType.BOOK).isEmpty());
    }

    @Test
    void matchesNormalizedTitleAndTypeWithoutCode() {
        var item = collectionService.addManualPublication("serviceuser", new ManualPublicationDto(
                "My comic", PublicationType.COMIC, "Writer", null, "First", "Series", "2"));
        var request = new ManualPublicationDto(" MY  COMIC ", PublicationType.COMIC,
                null, null, "Second", null, null);
        var matches = collectionService.checkDuplicates("serviceuser", request, null);
        assertEquals(1, matches.size());
        assertEquals(item.id(), matches.getFirst().item().id());
        assertEquals("First", matches.getFirst().item().edition());
        assertTrue(matches.getFirst().titleTypeMatch());
        assertFalse(matches.getFirst().codeMatch());
        assertTrue(collectionService.checkDuplicates("serviceuser", new ManualPublicationDto(
                "My comic", PublicationType.BOOK, null, null, null, null, null), null).isEmpty());
    }

    @Test
    void matchesEquivalentIsbnDespiteDifferentDetails() {
        var item = collectionService.addManualPublication("serviceuser", new ManualPublicationDto(
                "Original title", PublicationType.BOOK, null, "0-306-40615-2", null, null, null));
        var matches = collectionService.checkDuplicates("serviceuser", new ManualPublicationDto(
                "Other title", PublicationType.COMIC, null, "978-0-306-40615-7", null, null, null), null);
        assertEquals(1, matches.size());
        assertEquals(item.id(), matches.getFirst().item().id());
        assertTrue(matches.getFirst().codeMatch());
        assertFalse(matches.getFirst().titleTypeMatch());
    }

    @Test
    void requiresConfirmationBeforeCreatingDuplicate() {
        var request = new ManualPublicationDto("Duplicate", PublicationType.BOOK,
                null, null, null, null, null);
        collectionService.addManualPublication("serviceuser", request);
        var exception = assertThrows(ResponseStatusException.class,
                () -> collectionService.addManualPublication("serviceuser", request));
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        assertEquals(1, collectionService.getCollection("serviceuser").size());
    }

    @Test
    void excludesTheItemBeingEdited() {
        var request = new ManualPublicationDto("Same title", PublicationType.BOOK,
                null, null, null, null, null);
        var item = collectionService.addManualPublication("serviceuser", request);
        assertTrue(collectionService.checkDuplicates("serviceuser", request, item.id()).isEmpty());
        assertEquals(item.id(), collectionService.updatePublication("serviceuser", item.id(), request).id());
    }

    @Test
    void requiresConfirmationBeforeEditingIntoDuplicate() {
        var first = new ManualPublicationDto("First title", PublicationType.BOOK,
                null, null, null, null, null);
        var second = new ManualPublicationDto("Second title", PublicationType.BOOK,
                null, null, null, null, null);
        collectionService.addManualPublication("serviceuser", first);
        var item = collectionService.addManualPublication("serviceuser", second);
        var exception = assertThrows(ResponseStatusException.class,
                () -> collectionService.updatePublication("serviceuser", item.id(), first));
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        assertEquals("Second title", collectionService.getCollection("serviceuser").stream()
                .filter(saved -> saved.id().equals(item.id())).findFirst().orElseThrow().title());
    }

    @Test
    void allowsConfirmedDuplicateEdit() {
        var first = new ManualPublicationDto("First title", PublicationType.BOOK,
                null, null, null, null, null);
        collectionService.addManualPublication("serviceuser", first);
        var item = collectionService.addManualPublication("serviceuser", new ManualPublicationDto(
                "Other title", PublicationType.BOOK, null, null, null, null, null));
        assertEquals("First title", collectionService.updatePublication("serviceuser", item.id(), first, true).title());
        assertEquals(2, collectionService.getCollection("serviceuser").size());
    }
}
