package dk.hop.collection.dto;

public record DuplicateMatchDto(
        CollectionItemDto item,
        boolean codeMatch,
        boolean titleTypeMatch
) {
}
