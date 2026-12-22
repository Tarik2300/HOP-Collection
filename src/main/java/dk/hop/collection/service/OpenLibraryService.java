package dk.hop.collection.service;

import com.fasterxml.jackson.databind.JsonNode;
import dk.hop.collection.dto.BookDto;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.List;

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

        JsonNode response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/search.json")
                        .queryParam("q", "{query}")
                        .queryParam("limit", 20)
                        .queryParam("fields",
                                "key,title,author_name," +
                                "first_publish_year,cover_i")
                        .build(apiQuery))
                .retrieve()
                .body(JsonNode.class);

        List<BookDto> books = new ArrayList<>();

        if (response == null || !response.path("docs").isArray()) {
            throw new RestClientException("Invalid response from Open Library");
        }

        for (JsonNode book : response.path("docs")) {
            String key = book.path("key").asText("");
            String title = book.path("title").asText("");
            if (key.isBlank() || title.isBlank()) {
                continue;
            }

            List<String> authors = new ArrayList<>();

            for (JsonNode author : book.path("author_name")) {
                authors.add(author.asText());
            }

            Integer publishYear =
                    book.path("first_publish_year").isIntegralNumber()
                    ? book.get("first_publish_year").asInt()
                    : null;

            String coverUrl = book.path("cover_i").asLong(0) > 0
                    ? "https://covers.openlibrary.org/b/id/"
                        + book.get("cover_i").asText()
                        + "-M.jpg"
                    : null;

            books.add(new BookDto(
                    key,
                    title,
                    authors,
                    publishYear,
                    coverUrl
            ));
        }

        return books;
    }
}
