package dk.hop.collection.controller;

import dk.hop.collection.dto.BookDto;
import dk.hop.collection.service.OpenLibraryService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.List;

@RestController
@RequestMapping("/api/books")
public class BookController {

    private final OpenLibraryService bookService;

    public BookController(OpenLibraryService bookService) {
        this.bookService = bookService;
    }

    @GetMapping("/search")
    public List<BookDto> searchBooks(
            @RequestParam("q") String query) {

        // Validate before contacting the external API.
        if (query.length() > 200 || query.codePoints().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid search input");
        }

        if (query.isBlank()) {
            return List.of();
        }

        try {
            return bookService.searchBooks(query.trim());

        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid ISBN"
            );
        } catch (RestClientException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Unable to retrieve books from Open Library"
            );
        }
    }
}
