package de.dread.books;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import org.hibernate.annotations.processing.HQL;

import io.quarkus.data.hibernate.ManagedEntity;
import io.quarkus.data.hibernate.ManagedRepository;
import io.quarkus.data.hibernate.WithId;

@Entity
@Table(name = "books")
public class Book extends WithId.AutoUUID implements ManagedEntity.CustomId {

    public UUID ownerId;
    public String title;
    public String author;
    @Enumerated(EnumType.STRING)
    public BookFormat format;
    public long sizeBytes;
    public String sha256;
    public String coverType;
    @Enumerated(EnumType.STRING)
    public BookStatus status = BookStatus.PLANNED;
    public Instant finishedAt;
    public Integer pageCount;
    public Integer furthestPage;
    public Instant createdAt;
    public Instant updatedAt;
    @Embedded
    public ReadingProgress progress;

    public boolean hasProgress() {
        return progress != null && progress.updatedAt != null;
    }

    public interface Repo extends ManagedRepository.CustomId<Book, UUID> {

        @HQL("where id = :id and ownerId = :ownerId")
        Optional<Book> findOwned(UUID id, UUID ownerId);

        @HQL("where ownerId = :ownerId and sha256 = :sha256")
        Optional<Book> findBySha256(UUID ownerId, String sha256);

        @HQL("where coverType is null")
        List<Book> withoutCover();

        @HQL("where ownerId = :ownerId order by progress.updatedAt desc nulls last, createdAt desc")
        List<Book> listForOwner(UUID ownerId);
    }
}
