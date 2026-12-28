package dk.hop.collection.service;

import com.fasterxml.jackson.databind.JsonNode;
import dk.hop.collection.dto.BookDto;
import dk.hop.collection.dto.EditionDto;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class OpenLibraryService {

    private final RestClient restClient;

    public OpenLibraryService(RestClient.Builder builder) {
        this.restClient = builder
                .baseUrl("https://openlibrary.org")
                .build();
    }

    public List<BookDto> searchBooks(String query) {
        String apiQuery = IsbnEan.openLibraryQuery(query);
        String requestedIsbn = apiQuery.startsWith("isbn:")
                ? IsbnEan.validBookIsbn(apiQuery.substring(5))
                : null;

        JsonNode response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/search.json")
                        .queryParam("q", "{query}")
                        .queryParam("limit", 20)
                        .queryParam("fields", "key,title,author_name,first_publish_year,cover_i,"
                                + "editions,editions.key,editions.title,editions.isbn,"
                                + "editions.publisher,editions.publish_date,editions.cover_i")
                        .build(apiQuery))
                .retrieve()
                .body(JsonNode.class);

        if (response == null || !response.path("docs").isArray()) {
            throw new RestClientException("Invalid response from Open Library");
        }

        List<BookDto> books = new ArrayList<>();
        for (JsonNode book : response.path("docs")) {
            String key = libraryId(book.path("key").asText(""), "/works/", "W");
            String title = book.path("title").asText("");
            if (key == null || title.isBlank()) {
                continue;
            }

            Integer publishYear = book.path("first_publish_year").isIntegralNumber()
                    ? book.get("first_publish_year").asInt()
                    : null;

            books.add(new BookDto(
                    key,
                    title,
                    strings(book.path("author_name")),
                    publishYear,
                    coverUrl(book.path("cover_i")),
                    readEdition(book.path("editions").path("docs"), requestedIsbn)
            ));
        }
        return books;
    }

    private EditionDto readEdition(JsonNode editions, String requestedIsbn) {
        if (!editions.isArray()) {
            return null;
        }
        // Use the returned candidate only; do not combine metadata from different editions.
        for (JsonNode edition : editions) {
            String id = libraryId(edition.path("key").asText(""), "/books/", "M");
            if (id == null) {
                continue;
            }

            List<String> isbns = strings(edition.path("isbn")).stream()
                    .map(IsbnEan::validBookIsbn)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();

            // A work-level ISBN hit is not proof that this edition has the requested ISBN.
            if (requestedIsbn != null && !IsbnEan.matchesBookIsbn(requestedIsbn, isbns)) {
                continue;
            }

            List<String> dates = strings(edition.path("publish_date"));
            return new EditionDto(
                    id,
                    edition.path("title").asText(null),
                    isbns,
                    strings(edition.path("publisher")),
                    dates.isEmpty() ? null : dates.getFirst(),
                    coverUrl(edition.path("cover_i"))
            );
        }
        return null;
    }

    private List<String> strings(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node.isTextual() && !node.asText().isBlank()) {
            values.add(node.asText());
        } else if (node.isArray()) {
            for (JsonNode item : node) {
                if (item.isTextual() && !item.asText().isBlank()) {
                    values.add(item.asText());
                }
            }
        }
        return values;
    }

    private String libraryId(String key, String prefix, String suffix) {
        if (key.matches("OL[0-9]+" + suffix)) {
            return prefix + key;
        }
        return key.matches(prefix + "OL[0-9]+" + suffix) ? key : null;
    }

    private String coverUrl(JsonNode cover) {
        return cover.asLong(0) > 0
                ? "https://covers.openlibrary.org/b/id/" + cover.asLong() + "-M.jpg"
                : null;
    }
}
