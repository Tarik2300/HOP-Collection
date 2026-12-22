package dk.hop.collection.dto;

import java.time.LocalDateTime;

public record CollectionItemDto(

        Long id,
        Long publicationId,
        String externalId,
        String source,
        String title,
        String authors,
        Integer publishYear,
        String coverUrl,
        String type,
        String isbnEan,
        String edition,
        String seriesName,
        String seriesNumber,
        LocalDateTime addedAt

) {
}