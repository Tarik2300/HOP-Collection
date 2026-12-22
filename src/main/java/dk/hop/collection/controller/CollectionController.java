
package dk.hop.collection.controller;

import dk.hop.collection.dto.BookDto;
import dk.hop.collection.dto.CollectionItemDto;
import dk.hop.collection.dto.DuplicateMatchDto;
import dk.hop.collection.dto.ManualPublicationDto;
import dk.hop.collection.service.CollectionService;
import dk.hop.collection.model.PublicationType;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/collection")
public class CollectionController {

    private final CollectionService collectionService;


    public CollectionController(
            CollectionService collectionService) {

        this.collectionService = collectionService;
    }


    @GetMapping
    public List<CollectionItemDto> getCollection(
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "type", required = false) PublicationType type) {

        return collectionService.getCollection(query, type);
    }


    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CollectionItemDto addBook(
            @RequestBody BookDto book) {

        try {
            return collectionService.addBook(book);

        } catch (DataIntegrityViolationException exception) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Collection data conflicts with existing data"
            );
        }
    }


    @PostMapping("/manual")
    @ResponseStatus(HttpStatus.CREATED)
    public CollectionItemDto addManualPublication(
            @RequestBody ManualPublicationDto request,
            @RequestParam(name = "confirmDuplicate", defaultValue = "false") boolean confirmDuplicate) {
        return collectionService.addManualPublication(request, confirmDuplicate);
    }

    @PostMapping("/duplicates")
    public List<DuplicateMatchDto> checkDuplicates(
            @RequestBody ManualPublicationDto request,
            @RequestParam(name = "excludeId", required = false) Long excludedId) {
        return collectionService.checkDuplicates(request, excludedId);
    }

    @PutMapping("/{id}")
    public CollectionItemDto updatePublication(
            @PathVariable("id") Long id,
            @RequestBody ManualPublicationDto request,
            @RequestParam(name = "confirmDuplicate", defaultValue = "false") boolean confirmDuplicate) {
        return collectionService.updatePublication(id, request, confirmDuplicate);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeBook(@PathVariable("id") Long id) {

        collectionService.removeBook(id);
    }


    @GetMapping("/csrf")
    public CsrfToken getCsrfToken(CsrfToken token) {

        return token;
    }
}
