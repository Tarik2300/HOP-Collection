package dk.hop.collection.service;

import dk.hop.collection.dto.BookDto;
import dk.hop.collection.dto.ManualPublicationDto;
import dk.hop.collection.model.PublicationType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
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

    @Test
    void registersBookWithoutCodeOrApi() {
        var item = collectionService.addManualPublication(
                new ManualPublicationDto("  My book  ", PublicationType.BOOK,
                        null, null, null, null, null));

        assertNotNull(item.id());
        assertEquals("My book", item.title());
        assertEquals("MANUAL", item.source());
        assertNull(item.isbnEan());
        assertEquals("BOOK", item.type());
        assertTrue(collectionService.getCollection().stream()
                .anyMatch(saved -> saved.id().equals(item.id())));
    }

    @Test
    void registersComicWithOptionalDetails() {
        var item = collectionService.addManualPublication(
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
                () -> collectionService.addManualPublication(invalidTitle));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void rejectsMissingType() {
        var request = new ManualPublicationDto("Book", null,
                null, null, null, null, null);
        assertThrows(ResponseStatusException.class,
                () -> collectionService.addManualPublication(request));
    }

    @Test
    void rejectsInvalidCode() {
        var request = new ManualPublicationDto("Book", PublicationType.BOOK,
                null, "123", null, null, null);
        assertThrows(ResponseStatusException.class,
                () -> collectionService.addManualPublication(request));
    }

    @Test
    void existingApiRegistrationStillWorks() {
        var item = collectionService.addBook(new BookDto(
                "/works/OL123W", "API book", List.of("Author"), 2020, null));

        assertEquals("OPEN_LIBRARY", item.source());
        assertEquals("API book", item.title());
    }

    @Test
    void manualCopiesCanBeRegisteredSeparately() {
        var request = new ManualPublicationDto("Same title", PublicationType.BOOK,
                null, null, null, null, null);
        var first = collectionService.addManualPublication(request);
        var second = collectionService.addManualPublication(request);
        assertNotEquals(first.id(), second.id());
    }

    @Test
    void editsPublicationAndPersistsChanges() {
        var original = collectionService.addManualPublication(
                new ManualPublicationDto("Original", PublicationType.BOOK,
                        "Author", null, "First", null, null));
        Long id = original.id();

        collectionService.updatePublication(id,
                new ManualPublicationDto("Updated", PublicationType.COMIC,
                        null, "978-0-306-40615-7", null, "New series", "2"));

        entityManager.flush();
        entityManager.clear();

        var updated = collectionService.getCollection().stream()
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
        var original = collectionService.addManualPublication(
                new ManualPublicationDto("Original", PublicationType.BOOK,
                        null, null, null, null, null));

        var invalid = new ManualPublicationDto("Changed", PublicationType.COMIC,
                null, "123", null, null, null);

        var exception = assertThrows(ResponseStatusException.class,
                () -> collectionService.updatePublication(original.id(), invalid));
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());

        var stored = collectionService.getCollection().stream()
                .filter(item -> item.id().equals(original.id())).findFirst().orElseThrow();
        assertEquals("Original", stored.title());
        assertEquals("BOOK", stored.type());
    }

    @Test
    void removesCollectionItem() {
        var item = collectionService.addManualPublication(
                new ManualPublicationDto("Remove me", PublicationType.BOOK,
                        null, null, null, null, null));
        collectionService.removeBook(item.id());
        entityManager.flush();
        entityManager.clear();
        assertTrue(collectionService.getCollection().stream()
                .noneMatch(saved -> saved.id().equals(item.id())));
    }

    @Test
    void rejectsEditingUnknownItem() {
        var request = new ManualPublicationDto("Missing", PublicationType.BOOK,
                null, null, null, null, null);
        var exception = assertThrows(ResponseStatusException.class,
                () -> collectionService.updatePublication(-1L, request));
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }
}
