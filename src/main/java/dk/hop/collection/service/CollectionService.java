
package dk.hop.collection.service;

import dk.hop.collection.dto.BookDto;
import dk.hop.collection.dto.CollectionItemDto;
import dk.hop.collection.dto.DuplicateMatchDto;
import dk.hop.collection.dto.ManualPublicationDto;
import dk.hop.collection.model.CollectionItem;
import dk.hop.collection.model.AppUser;
import dk.hop.collection.model.Publication;
import dk.hop.collection.model.PublicationType;
import dk.hop.collection.repository.CollectionItemRepository;
import dk.hop.collection.repository.AppUserRepository;
import dk.hop.collection.repository.PublicationRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class CollectionService {

    private final PublicationRepository publicationRepository;
    private final CollectionItemRepository collectionItemRepository;
    private final AppUserRepository userRepository;


    public CollectionService(
            PublicationRepository publicationRepository,
            CollectionItemRepository collectionItemRepository,
            AppUserRepository userRepository) {

        this.publicationRepository = publicationRepository;
        this.collectionItemRepository = collectionItemRepository;
        this.userRepository = userRepository;
    }


    @Transactional(readOnly = true)
    public List<CollectionItemDto> getCollection(String username) {
        return getCollection(username, null, null);
    }

    @Transactional(readOnly = true)
    public List<CollectionItemDto> getCollection(String username, String query, PublicationType type) {
        AppUser owner = requireOwner(username);
        String search = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        String code = searchCode(search);

        return collectionItemRepository
                .findAllByOwner_IdOrderByAddedAtDesc(owner.getId())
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
    public CollectionItemDto addBook(String username, BookDto book) {

        AppUser owner = requireOwner(username);

        validateBook(book);

        // Each owner gets a private copy of the external publication.
        // The existing unique source/storage-key constraint prevents concurrent duplicates.
        String storageKey = owner.getId() + ":" + book.externalId();

        Publication publication = publicationRepository
                .findBySourceAndStorageKey(
                        "OPEN_LIBRARY",
                        storageKey
                )
                .orElseGet(() -> createPublication(book, storageKey));

        if (collectionItemRepository
                .existsByOwner_IdAndPublication_Id(owner.getId(), publication.getId())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Book is already in your collection"
            );
        }

        CollectionItem item = new CollectionItem(publication, owner);

        CollectionItem savedItem =
                collectionItemRepository.save(item);

        return toDto(savedItem);
    }


    @Transactional
    public CollectionItemDto addManualPublication(String username, ManualPublicationDto request) {
        return addManualPublication(username, request, false);
    }

    @Transactional
    public CollectionItemDto addManualPublication(String username, ManualPublicationDto request, boolean confirmDuplicate) {
        AppUser owner = requireOwner(username);
        ManualPublicationDto data = validatePublication(request);
        requireDuplicateConfirmation(owner, data, null, confirmDuplicate);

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
        return toDto(collectionItemRepository.save(new CollectionItem(saved, owner)));
    }

    @Transactional
    public CollectionItemDto updatePublication(String username, Long id, ManualPublicationDto request) {
        return updatePublication(username, id, request, false);
    }

    @Transactional
    public CollectionItemDto updatePublication(String username, Long id, ManualPublicationDto request, boolean confirmDuplicate) {
        AppUser owner = requireOwner(username);
        CollectionItem item = findItem(owner, id);
        ManualPublicationDto data = validatePublication(request);
        requireDuplicateConfirmation(owner, data, id, confirmDuplicate);

        // This publication belongs to this collection item alone.
        item.getPublication().updateDetails(data.title(), data.authors(), data.type(),
                data.isbnEan(), data.edition(), data.seriesName(), data.seriesNumber());

        // JPA saves changes to the managed publication when the transaction commits.
        return toDto(item);
    }

    @Transactional(readOnly = true)
    public List<DuplicateMatchDto> checkDuplicates(String username, ManualPublicationDto request, Long excludedId) {
        AppUser owner = requireOwner(username);
        if (excludedId != null) {
            findItem(owner, excludedId);
        }
        return findDuplicates(owner, validatePublication(request), excludedId);
    }

    private void requireDuplicateConfirmation(AppUser owner, ManualPublicationDto data, Long excludedId,
                                              boolean confirmDuplicate) {
        if (!confirmDuplicate && !findDuplicates(owner, data, excludedId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Possible duplicate. Confirmation is required.");
        }
    }

    private List<DuplicateMatchDto> findDuplicates(AppUser owner, ManualPublicationDto data, Long excludedId) {
        List<DuplicateMatchDto> matches = new ArrayList<>();
        String code = IsbnEan.comparisonCode(data.isbnEan());
        String title = normalizeTitle(data.title());

        for (CollectionItem item : collectionItemRepository.findAllByOwner_IdOrderByAddedAtDesc(owner.getId())) {
            if (item.getId().equals(excludedId)) {
                continue;
            }

            Publication publication = item.getPublication();
            boolean codeMatch = code != null && code.equals(searchCode(publication.getIsbnEan()));
            boolean titleTypeMatch = data.type() == publication.getType()
                    && title.equals(normalizeTitle(publication.getTitle()));

            if (codeMatch || titleTypeMatch) {
                matches.add(new DuplicateMatchDto(toDto(item), codeMatch, titleTypeMatch));
            }
        }
        return matches;
    }

    private String normalizeTitle(String title) {
        return title.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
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
    public void removeBook(String username, Long id) {
        AppUser owner = requireOwner(username);
        CollectionItem item = findItem(owner, id);
        Publication publication = item.getPublication();

        collectionItemRepository.delete(item);
        collectionItemRepository.flush();

        if (!collectionItemRepository.existsByPublication_Id(publication.getId())) {
            publicationRepository.delete(publication);
        }
    }

    private AppUser requireOwner(String username) {
        if (username == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private CollectionItem findItem(AppUser owner, Long id) {
        return collectionItemRepository.findByIdAndOwner_Id(id, owner.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Collection item not found"));
    }


    private Publication createPublication(BookDto book, String storageKey) {

        String authors =
                book.authors() == null || book.authors().isEmpty()
                        ? "Unknown author"
                        : String.join(", ", book.authors());

        Publication publication = new Publication(
                storageKey,
                "OPEN_LIBRARY",
                book.title(),
                authors,
                book.publishYear(),
                book.coverUrl(),
                PublicationType.BOOK
        );

        publication.setApiWorkId(book.externalId());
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
