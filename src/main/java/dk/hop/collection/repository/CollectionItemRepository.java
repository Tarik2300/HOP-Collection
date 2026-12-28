package dk.hop.collection.repository;

import dk.hop.collection.model.CollectionItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CollectionItemRepository extends JpaRepository<CollectionItem, Long> {

    boolean existsByOwner_IdAndPublication_Id(Long ownerId, Long publicationId);

    List<CollectionItem> findAllByOwner_IdOrderByAddedAtDesc(Long ownerId);

    Optional<CollectionItem> findByIdAndOwner_Id(Long id, Long ownerId);

    boolean existsByPublication_Id(Long publicationId);
}
