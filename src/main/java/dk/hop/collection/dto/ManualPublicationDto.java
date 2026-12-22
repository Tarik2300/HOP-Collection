package dk.hop.collection.dto;

import dk.hop.collection.model.PublicationType;

public record ManualPublicationDto(
        String title,
        PublicationType type,
        String authors,
        String isbnEan,
        String edition,
        String seriesName,
        String seriesNumber
) {
}
