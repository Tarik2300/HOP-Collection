package dk.hop.collection.service;

import dk.hop.collection.dto.BookDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.SocketTimeoutException;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.hamcrest.Matchers.startsWith;

class OpenLibraryServiceTest {

    private MockRestServiceServer server;
    private OpenLibraryService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new OpenLibraryService(builder);
    }

    @Test
    void mapsTitleAuthorYearAndCover() {
        server.expect(requestTo(startsWith("https://openlibrary.org/search.json?")))
                .andExpect(queryParam("q", "Dune"))
                .andExpect(queryParam("limit", "20"))
                .andRespond(withSuccess("""
                        {"docs":[{"key":"/works/OL1W","title":"Dune",
                        "author_name":["Frank Herbert"],"first_publish_year":1965,"cover_i":123}]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(service.searchBooks("Dune")).containsExactly(
                new BookDto("/works/OL1W", "Dune", List.of("Frank Herbert"),
                        1965, "https://covers.openlibrary.org/b/id/123-M.jpg"));
        server.verify();
    }

    @Test
    void handlesMissingMetadataAndSkipsInvalidRecords() {
        server.expect(requestTo(startsWith("https://openlibrary.org/search.json?")))
                .andRespond(withSuccess("""
                        {"docs":[{"key":"/works/OL2W","title":"Comic"},
                        {"key":"/works/OL3W"}, {"title":"No ID"}]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(service.searchBooks("Comic")).containsExactly(
                new BookDto("/works/OL2W", "Comic", List.of(), null, null));
        server.verify();
    }

    @Test
    void handlesNoMatches() {
        server.expect(requestTo(startsWith("https://openlibrary.org/search.json?")))
                .andRespond(withSuccess("{\"docs\":[]}", MediaType.APPLICATION_JSON));

        assertThat(service.searchBooks("unknown")).isEmpty();
        server.verify();
    }

    @Test
    void encodesSpecialCharactersInQuery() {
        server.expect(requestTo(startsWith("https://openlibrary.org/search.json?")))
                .andExpect(request -> assertThat(request.getURI().getRawQuery())
                        .contains("q=A%26B%20%2B%20C"))
                .andRespond(withSuccess("{\"docs\":[]}", MediaType.APPLICATION_JSON));

        service.searchBooks("A&B + C");
        server.verify();
    }

    @Test
    void searchesByNormalizedIsbn10() {
        server.expect(requestTo(startsWith("https://openlibrary.org/search.json?")))
                .andExpect(request -> assertThat(request.getURI().getQuery())
                        .contains("q=isbn:0441172717"))
                .andRespond(withSuccess("""
                        {"docs":[{"key":"/works/OL1W","title":"Dune"}]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(service.searchBooks("0-441-17271-7")).extracting(BookDto::title)
                .containsExactly("Dune");
        server.verify();
    }

    @Test
    void searchesByNormalizedIsbn13() {
        server.expect(requestTo(startsWith("https://openlibrary.org/search.json?")))
                .andExpect(request -> assertThat(request.getURI().getQuery())
                        .contains("q=isbn:9780441172719"))
                .andRespond(withSuccess("{\"docs\":[]}", MediaType.APPLICATION_JSON));

        assertThat(service.searchBooks("978 0 441 17271 9")).isEmpty();
        server.verify();
    }

    @Test
    void keepsNumericTitleAsText() {
        server.expect(requestTo(startsWith("https://openlibrary.org/search.json?")))
                .andExpect(queryParam("q", "1984"))
                .andRespond(withSuccess("{\"docs\":[]}", MediaType.APPLICATION_JSON));

        assertThat(service.searchBooks("1984")).isEmpty();
        server.verify();
    }

    @Test
    void rejectsInvalidIsbnWithoutCallingApi() {
        assertThatThrownBy(() -> service.searchBooks("9780441172710"))
                .isInstanceOf(IllegalArgumentException.class);
        server.verify();
    }

    @Test
    void rejectsMalformedResponse() {
        server.expect(requestTo(startsWith("https://openlibrary.org/search.json?")))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.searchBooks("Dune"))
                .isInstanceOf(RestClientException.class);
        server.verify();
    }

    @Test
    void propagatesApiFailure() {
        server.expect(requestTo(startsWith("https://openlibrary.org/search.json?")))
                .andRespond(withServerError());

        assertThatThrownBy(() -> service.searchBooks("Dune"))
                .isInstanceOf(RestClientException.class);
        server.verify();
    }

    @Test
    void propagatesTimeout() {
        server.expect(requestTo(startsWith("https://openlibrary.org/search.json?")))
                .andRespond(withException(new SocketTimeoutException("timeout")));

        assertThatThrownBy(() -> service.searchBooks("Dune"))
                .isInstanceOf(RestClientException.class);
        server.verify();
    }
}
