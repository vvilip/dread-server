package de.dread.quotes;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import org.hibernate.annotations.processing.HQL;

import io.quarkus.data.hibernate.ManagedEntity;
import io.quarkus.data.hibernate.ManagedRepository;
import io.quarkus.data.hibernate.WithId;

@Entity
@Table(name = "quotes")
public class Quote extends WithId.AutoUUID implements ManagedEntity.CustomId {

    public UUID userId;
    public UUID bookId;
    public String bookTitle;
    public String bookAuthor;
    public String text;
    public String note;
    public String anchor;
    public Integer page;
    public Double percentage;
    public Instant createdAt;
    public Instant updatedAt;

    public interface Repo extends ManagedRepository.CustomId<Quote, UUID> {

        @HQL("where userId = :userId order by createdAt desc")
        List<Quote> forUser(UUID userId);

        @HQL("where userId = :userId and bookId = :bookId order by createdAt desc")
        List<Quote> forBook(UUID userId, UUID bookId);
    }
}
