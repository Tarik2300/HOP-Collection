
package dk.hop.collection.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "collection_items",
    uniqueConstraints = @UniqueConstraint(
        columnNames = "publication_id"
    )
)
public class CollectionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "publication_id",
        nullable = false
    )
    private Publication publication;

    @Column(nullable = false)
    private LocalDateTime addedAt;


    protected CollectionItem() {
    }


    public CollectionItem(Publication publication) {

        this.publication = publication;
        this.addedAt = LocalDateTime.now();
    }


    public Long getId() {
        return id;
    }

    public Publication getPublication() {
        return publication;
    }

    public LocalDateTime getAddedAt() {
        return addedAt;
    }
}
