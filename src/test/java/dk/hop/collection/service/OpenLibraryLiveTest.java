package dk.hop.collection.service;

import dk.hop.collection.dto.BookDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

// Opt-in only: normal regression tests must not depend on Open Library.
@EnabledIfEnvironmentVariable(named = "HOP_LIVE_API_TEST", matches = "true")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:live-api-test",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class OpenLibraryLiveTest {

    @Autowired
    private OpenLibraryService service;

    @Test
    void measureSmallCatalogueSample() throws InterruptedException {
        String[][] cases = {
                {"Dune Frank Herbert", "Dune", "Herbert"},
                {"Watchmen Alan Moore", "Watchmen", "Moore"},
                {"Pride and Prejudice Jane Austen", "Pride and Prejudice", "Austen"},
                {"9780441172719", "Dune", "Herbert"},
                {"0441172717", "Dune", "Herbert"},
                {"zzzxxyhopunknownwork20261228", "", ""}
        };
        List<String> problems = new ArrayList<>();
        int consecutiveFailures = 0;
        for (String[] sample : cases) {
            // Low-volume, sequential requests; no retries or parallel calls.
            Thread.sleep(1200);
            long start = System.nanoTime();
            try {
                List<BookDto> books = service.searchBooks(sample[0]);
                long ms = (System.nanoTime() - start) / 1_000_000;
                long expected = books.stream().filter(book -> !sample[1].isEmpty()
                        && book.title().toLowerCase(Locale.ROOT).contains(sample[1].toLowerCase(Locale.ROOT))
                        && book.authors().stream().anyMatch(author ->
                            author.toLowerCase(Locale.ROOT).contains(sample[2].toLowerCase(Locale.ROOT)))).count();
                long editions = books.stream().filter(book -> book.edition() != null).count();
                long noCode = books.stream().filter(book -> book.edition() == null
                        || book.edition().isbns().isEmpty()).count();
                long noAuthor = books.stream().filter(book -> book.authors().isEmpty()).count();
                long noCover = books.stream().filter(book -> book.coverUrl() == null
                        && (book.edition() == null || book.edition().coverUrl() == null)).count();
                System.out.printf("PB18 | %s | %d ms | results=%d | expected=%d | editions=%d | noCode=%d | noAuthor=%d | noCover=%d%n",
                        sample[0], ms, books.size(), expected, editions, noCode, noAuthor, noCover);
                for (BookDto book : books.stream().limit(3).toList()) {
                    System.out.printf("PB18 candidate | %s | %s | %s | %s%n", book.title(), book.authors(),
                            book.edition() == null ? "no confirmed edition" : book.edition().editionId(),
                            book.edition() == null ? List.of() : book.edition().isbns());
                }
                if (!sample[1].isEmpty() && expected == 0) {
                    problems.add(sample[0] + ": expected title/author not found");
                }
                if (sample[1].isEmpty() && !books.isEmpty()) {
                    problems.add(sample[0] + ": unexpected search candidates");
                }
                consecutiveFailures = 0;
            } catch (RestClientException error) {
                long ms = (System.nanoTime() - start) / 1_000_000;
                System.out.printf("PB18 | %s | %d ms | ERROR %s%n", sample[0], ms, error.getMessage());
                problems.add(sample[0] + ": " + error.getClass().getSimpleName());
                consecutiveFailures++;
                // Respect service errors and rate limiting; do not keep requesting.
                if (consecutiveFailures >= 2 || (error instanceof RestClientResponseException response
                        && (response.getStatusCode().value() == 403 || response.getStatusCode().value() == 429))) {
                    System.out.println("PB18 | remaining samples not run due to API/network errors");
                    break;
                }
            }
        }
        assertThat(problems).as("Live sample observations (not a stable CI dependency)").isEmpty();
    }
}
