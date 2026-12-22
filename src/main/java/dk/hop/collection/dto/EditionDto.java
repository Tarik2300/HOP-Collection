package dk.hop.collection.dto;

import java.util.List;

// A candidate edition is separate from the work-level search result.
public record EditionDto(
        String editionId,
        String title,
        List<String> isbns,
        List<String> publishers,
        String publishDate,
        String coverUrl
) {
}
