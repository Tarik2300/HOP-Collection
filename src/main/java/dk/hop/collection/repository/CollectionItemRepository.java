package dk.hop.collection.repository;

import dk.hop.collection.model.CollectionItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CollectionItemRepository
        extends JpaRepository<CollectionItem, Long> {

    boolean existsByPublication_Id(Long publicationId);

    List<CollectionItem> findAllByOrderByAddedAtDesc();
}