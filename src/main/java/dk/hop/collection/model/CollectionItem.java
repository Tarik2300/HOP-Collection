
package dk.hop.collection.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.Objects;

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

    // Nullable only to preserve old, ownerless records when upgrading the local database.
    // New collection items always have an owner (see constructor).
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private AppUser owner;

    @Column(nullable = false)
    private LocalDateTime addedAt;


    protected CollectionItem() {
    }


    public CollectionItem(Publication publication, AppUser owner) {

        this.publication = Objects.requireNonNull(publication);
        this.owner = Objects.requireNonNull(owner);
        this.addedAt = LocalDateTime.now();
    }


    public Long getId() {
        return id;
    }

    public Publication getPublication() {
        return publication;
    }

    public AppUser getOwner() {
        return owner;
    }

    public LocalDateTime getAddedAt() {
        return addedAt;
    }
}
