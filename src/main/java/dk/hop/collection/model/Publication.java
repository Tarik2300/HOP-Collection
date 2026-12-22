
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
    private String storageKey;

    // The real external work ID is kept separately from the owner-specific storage key.
    @Column(name = "api_work_id")
    private String apiWorkId;

    @Column(nullable = false)
    private String source;

    @Column(nullable = false, length = 1000)
    private String title;

    @Column(length = 2000)
    private String authors;

    @Column(length = 13)
    private String isbnEan;

    private String edition;
    private String seriesName;
    private String seriesNumber;

    private Integer publishYear;

    @Column(length = 1000)
    private String coverUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PublicationType type;


    protected Publication() {
    }


    public Publication(
            String storageKey,
            String source,
            String title,
            String authors,
            Integer publishYear,
            String coverUrl,
            PublicationType type) {

        this(storageKey, source, title, authors, publishYear, coverUrl, type,
                null, null, null, null);
    }

    public Publication(
            String storageKey,
            String source,
            String title,
            String authors,
            Integer publishYear,
            String coverUrl,
            PublicationType type,
            String isbnEan,
            String edition,
            String seriesName,
            String seriesNumber) {

        this.storageKey = storageKey;
        this.source = source;
        this.title = title;
        this.authors = authors;
        this.publishYear = publishYear;
        this.coverUrl = coverUrl;
        this.type = type;
        this.isbnEan = isbnEan;
        this.edition = edition;
        this.seriesName = seriesName;
        this.seriesNumber = seriesNumber;
    }


    public void updateDetails(String title, String authors, PublicationType type,
                              String isbnEan, String edition, String seriesName,
                              String seriesNumber) {
        this.title = title;
        this.authors = authors;
        this.type = type;
        this.isbnEan = isbnEan;
        this.edition = edition;
        this.seriesName = seriesName;
        this.seriesNumber = seriesNumber;
    }

    public Long getId() {
        return id;
    }

    public String getExternalId() {
        return apiWorkId != null ? apiWorkId : storageKey;
    }

    public void setApiWorkId(String apiWorkId) {
        this.apiWorkId = apiWorkId;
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

    public String getIsbnEan() {
        return isbnEan;
    }

    public String getEdition() {
        return edition;
    }

    public String getSeriesName() {
        return seriesName;
    }

    public String getSeriesNumber() {
        return seriesNumber;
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
