package dk.hop.collection.controller;

import dk.hop.collection.service.OpenLibraryService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class BookControllerTest {

    private final OpenLibraryService service = mock(OpenLibraryService.class);
    private final BookController controller = new BookController(service);

    @Test
    void blankQueryDoesNotCallApi() {
        assertThat(controller.searchBooks(" ")).isEmpty();
        verifyNoInteractions(service);
    }

    @Test
    void apiFailureReturnsBadGateway() {
        when(service.searchBooks("Dune")).thenThrow(new RestClientException("Unavailable"));

        assertThatThrownBy(() -> controller.searchBooks(" Dune "))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }
}
