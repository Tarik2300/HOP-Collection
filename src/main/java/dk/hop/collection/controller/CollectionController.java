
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
import java.security.Principal;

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
            Principal principal,
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "type", required = false) PublicationType type) {

        return collectionService.getCollection(principal.getName(), query, type);
    }


    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CollectionItemDto addBook(
            Principal principal,
            @RequestBody BookDto book) {

        try {
            return collectionService.addBook(principal.getName(), book);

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
            Principal principal,
            @RequestBody ManualPublicationDto request,
            @RequestParam(name = "confirmDuplicate", defaultValue = "false") boolean confirmDuplicate) {
        return collectionService.addManualPublication(principal.getName(), request, confirmDuplicate);
    }

    @PostMapping("/duplicates")
    public List<DuplicateMatchDto> checkDuplicates(
            Principal principal,
            @RequestBody ManualPublicationDto request,
            @RequestParam(name = "excludeId", required = false) Long excludedId) {
        return collectionService.checkDuplicates(principal.getName(), request, excludedId);
    }

    @PutMapping("/{id}")
    public CollectionItemDto updatePublication(
            Principal principal,
            @PathVariable("id") Long id,
            @RequestBody ManualPublicationDto request,
            @RequestParam(name = "confirmDuplicate", defaultValue = "false") boolean confirmDuplicate) {
        return collectionService.updatePublication(principal.getName(), id, request, confirmDuplicate);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeBook(Principal principal, @PathVariable("id") Long id) {

        collectionService.removeBook(principal.getName(), id);
    }


    @GetMapping("/csrf")
    public CsrfToken getCsrfToken(CsrfToken token) {

        return token;
    }
}
