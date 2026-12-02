package de.dread.stats;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import org.hibernate.annotations.processing.HQL;

import io.quarkus.data.hibernate.ManagedEntity;
import io.quarkus.data.hibernate.ManagedRepository;
import io.quarkus.data.hibernate.WithId;

@Entity
@Table(name = "reading_activity")
public class ReadingActivity extends WithId.AutoUUID implements ManagedEntity.CustomId {

    public UUID userId;
    public UUID bookId;
    public LocalDate day;
    public int pages;
    public int seconds;

    public interface Repo extends ManagedRepository.CustomId<ReadingActivity, UUID> {

        @HQL("where userId = :userId and bookId = :bookId and day = :day")
        Optional<ReadingActivity> find(UUID userId, UUID bookId, LocalDate day);

        @HQL("where userId = :userId and day >= :from and day <= :to order by day")
        List<ReadingActivity> inRange(UUID userId, LocalDate from, LocalDate to);

        @HQL("select coalesce(sum(pages), 0) from ReadingActivity where userId = :userId")
        long totalPages(UUID userId);
    }
}
