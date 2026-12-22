package dk.hop.collection.dto;

import java.util.List;

public record BookDto(
        String externalId,
        String title,
        List<String> authors,
        Integer publishYear,
        String coverUrl,
        EditionDto edition
) {
    // Keep existing work-only registrations and tests compatible.
    public BookDto(String externalId, String title, List<String> authors,
                   Integer publishYear, String coverUrl) {
        this(externalId, title, authors, publishYear, coverUrl, null);
    }
}
