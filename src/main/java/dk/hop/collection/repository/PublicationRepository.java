package dk.hop.collection.repository;

import dk.hop.collection.model.Publication;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PublicationRepository
        extends JpaRepository<Publication, Long> {

    Optional<Publication> findBySourceAndExternalId(
            String source,
            String externalId
    );
}