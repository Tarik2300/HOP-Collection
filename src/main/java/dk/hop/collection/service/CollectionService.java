
package dk.hop.collection.service;

import dk.hop.collection.dto.BookDto;
import dk.hop.collection.dto.CollectionItemDto;
import dk.hop.collection.dto.ManualPublicationDto;
import dk.hop.collection.model.CollectionItem;
import dk.hop.collection.model.Publication;
import dk.hop.collection.model.PublicationType;
import dk.hop.collection.repository.CollectionItemRepository;
import dk.hop.collection.repository.PublicationRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class CollectionService {

    private final PublicationRepository publicationRepository;
    private final CollectionItemRepository collectionItemRepository;


    public CollectionService(
            PublicationRepository publicationRepository,
            CollectionItemRepository collectionItemRepository) {

        this.publicationRepository = publicationRepository;
        this.collectionItemRepository = collectionItemRepository;
    }


    @Transactional(readOnly = true)
    public List<CollectionItemDto> getCollection() {
        return getCollection(null, null);
    }

    @Transactional(readOnly = true)
    public List<CollectionItemDto> getCollection(String query, PublicationType type) {
        String search = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        String code = searchCode(search);

        return collectionItemRepository
                .findAllByOrderByAddedAtDesc()
                .stream()
                .filter(item -> type == null || item.getPublication().getType() == type)
                .filter(item -> matchesSearch(item.getPublication(), search, code))
                .map(this::toDto)
                .toList();
    }

    private boolean matchesSearch(Publication publication, String search, String code) {
        return search.isEmpty()
                || contains(publication.getTitle(), search)
                || contains(publication.getSeriesName(), search)
                || (code != null && code.equals(searchCode(publication.getIsbnEan())));
    }

    private boolean contains(String value, String search) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(search);
    }

    private String searchCode(String value) {
        try {
            return IsbnEan.comparisonCode(value);
        } catch (IllegalArgumentException exception) {
            // Search text need not be a valid ISBN/EAN.
            return null;
        }
    }


    @Transactional
    public CollectionItemDto addBook(BookDto book) {

        validateBook(book);

        Publication publication = publicationRepository
                .findBySourceAndExternalId(
                        "OPEN_LIBRARY",
                        book.externalId()
                )
                .orElseGet(() -> createPublication(book));

        if (collectionItemRepository
                .existsByPublication_Id(publication.getId())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Book is already in your collection"
            );
        }

        CollectionItem item = new CollectionItem(publication);

        CollectionItem savedItem =
                collectionItemRepository.save(item);

        return toDto(savedItem);
    }


    @Transactional
    public CollectionItemDto addManualPublication(ManualPublicationDto request) {
        ManualPublicationDto data = validatePublication(request);

        // A manual item has no external API ID, so use a locally generated ID.
        Publication publication = new Publication(
                UUID.randomUUID().toString(),
                "MANUAL",
                data.title(),
                data.authors(),
                null,
                null,
                data.type(),
                data.isbnEan(),
                data.edition(),
                data.seriesName(),
                data.seriesNumber()
        );

        Publication saved = publicationRepository.save(publication);
        return toDto(collectionItemRepository.save(new CollectionItem(saved)));
    }

    @Transactional
    public CollectionItemDto updatePublication(Long id, ManualPublicationDto request) {
        CollectionItem item = findItem(id);
        ManualPublicationDto data = validatePublication(request);

        // Each publication currently belongs to at most one collection item.
        // When user ownership is added, edits must remain isolated per user.
        item.getPublication().updateDetails(data.title(), data.authors(), data.type(),
                data.isbnEan(), data.edition(), data.seriesName(), data.seriesNumber());

        // JPA saves changes to the managed publication when the transaction commits.
        return toDto(item);
    }

    private ManualPublicationDto validatePublication(ManualPublicationDto request) {
        if (request == null || request.title() == null
                || request.title().isBlank() || request.type() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Title and type are required");
        }

        String isbnEan;
        try {
            isbnEan = IsbnEan.normalize(request.isbnEan());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid ISBN/EAN");
        }

        return new ManualPublicationDto(
                optionalText(request.title(), 1000),
                request.type(),
                optionalText(request.authors(), 2000),
                isbnEan,
                optionalText(request.edition(), 255),
                optionalText(request.seriesName(), 255),
                optionalText(request.seriesNumber(), 255)
        );
    }

    private String optionalText(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.length() > maxLength) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Field is too long");
        }
        return trimmed;
    }

    @Transactional
    public void removeBook(Long id) {

        collectionItemRepository.delete(findItem(id));
    }

    private CollectionItem findItem(Long id) {
        return collectionItemRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Collection item not found"));
    }


    private Publication createPublication(BookDto book) {

        String authors =
                book.authors() == null || book.authors().isEmpty()
                        ? "Unknown author"
                        : String.join(", ", book.authors());

        Publication publication = new Publication(
                book.externalId(),
                "OPEN_LIBRARY",
                book.title(),
                authors,
                book.publishYear(),
                book.coverUrl(),
                PublicationType.BOOK
        );

        return publicationRepository.save(publication);
    }


    private void validateBook(BookDto book) {

        if (book == null
                || book.externalId() == null
                || !book.externalId().matches("/works/OL[0-9]+W")
                || book.title() == null
                || book.title().isBlank()
                || book.title().length() > 1000) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid book data"
            );
        }

        if (book.authors() != null
                && (book.authors().stream().anyMatch(a -> a == null)
                || String.join(", ", book.authors()).length() > 2000)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid author data"
            );
        }

        if (book.coverUrl() != null
                && (book.coverUrl().length() > 1000
                || !book.coverUrl().matches(
                    "https://covers\\.openlibrary\\.org/b/id/[0-9]+-M\\.jpg"
                ))) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid cover URL"
            );
        }
    }


    private CollectionItemDto toDto(CollectionItem item) {

        Publication publication = item.getPublication();

        return new CollectionItemDto(
                item.getId(),
                publication.getId(),
                publication.getExternalId(),
                publication.getSource(),
                publication.getTitle(),
                publication.getAuthors(),
                publication.getPublishYear(),
                publication.getCoverUrl(),
                publication.getType().name(),
                publication.getIsbnEan(),
                publication.getEdition(),
                publication.getSeriesName(),
                publication.getSeriesNumber(),
                item.getAddedAt()
        );
    }
}
