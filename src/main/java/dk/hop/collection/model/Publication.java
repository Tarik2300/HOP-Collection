
package dk.hop.collection.model;

import jakarta.persistence.*;

@Entity
@Table(
    name = "publications",
    uniqueConstraints = @UniqueConstraint(
        columnNames = {"source", "external_id"}
    )
)
public class Publication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "external_id", nullable = false)
    private String externalId;

    @Column(nullable = false)
    private String source;

    @Column(nullable = false, length = 1000)
    private String title;

    @Column(length = 2000)
    private String authors;

    private Integer publishYear;

    @Column(length = 1000)
    private String coverUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PublicationType type;


    protected Publication() {
    }


    public Publication(
            String externalId,
            String source,
            String title,
            String authors,
            Integer publishYear,
            String coverUrl,
            PublicationType type) {

        this.externalId = externalId;
        this.source = source;
        this.title = title;
        this.authors = authors;
        this.publishYear = publishYear;
        this.coverUrl = coverUrl;
        this.type = type;
    }


    public Long getId() {
        return id;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getSource() {
        return source;
    }

    public String getTitle() {
        return title;
    }

    public String getAuthors() {
        return authors;
    }

    public Integer getPublishYear() {
        return publishYear;
    }

    public String getCoverUrl() {
        return coverUrl;
    }

    public PublicationType getType() {
        return type;
    }
}
