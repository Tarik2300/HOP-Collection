package dk.hop.collection.dto;

import java.util.List;

public record BookDto(
        String externalId,
        String title,
        List<String> authors,
        Integer publishYear,
        String coverUrl
) {
}