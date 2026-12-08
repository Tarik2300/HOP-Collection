package dk.hop.collection.service;

import com.fasterxml.jackson.databind.JsonNode;
import dk.hop.collection.dto.BookDto;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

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

        JsonNode response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/search.json")
                        .queryParam("q", query)
                        .queryParam("limit", 20)
                        .queryParam("fields",
                                "key,title,author_name," +
                                "first_publish_year,cover_i")
                        .build())
                .retrieve()
                .body(JsonNode.class);

        List<BookDto> books = new ArrayList<>();

        if (response == null) {
            return books;
        }

        for (JsonNode book : response.path("docs")) {

            List<String> authors = new ArrayList<>();

            for (JsonNode author : book.path("author_name")) {
                authors.add(author.asText());
            }

            Integer publishYear =
                    book.hasNonNull("first_publish_year")
                    ? book.get("first_publish_year").asInt()
                    : null;

            String coverUrl = book.hasNonNull("cover_i")
                    ? "https://covers.openlibrary.org/b/id/"
                        + book.get("cover_i").asText()
                        + "-M.jpg"
                    : null;

            books.add(new BookDto(
                    book.path("key").asText(),
                    book.path("title").asText(),
                    authors,
                    publishYear,
                    coverUrl
            ));
        }

        return books;
    }
}