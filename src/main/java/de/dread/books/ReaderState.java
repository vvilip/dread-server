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
@Table(name = "reader_states")
public class ReaderState extends WithId.AutoUUID implements ManagedEntity.CustomId, ReadingState {

    public UUID userId;
    public UUID bookId;
    @Enumerated(EnumType.STRING)
    public BookStatus status = BookStatus.PLANNED;
    public Instant finishedAt;
    public Integer furthestPage;
    public Integer rating;
    @Embedded
    public ReadingProgress progress;

    static ReaderState fresh(UUID userId, UUID bookId) {
        var state = new ReaderState();
        state.userId = userId;
        state.bookId = bookId;
        return state;
    }

    @Override
    public BookStatus shelfStatus() {
        return status;
    }

    @Override
    public Instant finishedTime() {
        return finishedAt;
    }

    @Override
    public Integer furthestPageRead() {
        return furthestPage;
    }

    @Override
    public Integer rating() {
        return rating;
    }

    @Override
    public void rate(Integer newRating) {
        rating = newRating;
    }

    @Override
    public ReadingProgress currentProgress() {
        return progress;
    }

    @Override
    public void changeStatus(BookStatus newStatus) {
        status = newStatus;
        finishedAt = newStatus == BookStatus.DONE ? Instant.now() : null;
    }

    @Override
    public void reachPage(int page) {
        if (furthestPage == null || page > furthestPage) {
            furthestPage = page;
        }
    }

    @Override
    public void recordProgress(ReadingProgress newProgress) {
        progress = newProgress;
    }

    public interface Repo extends ManagedRepository.CustomId<ReaderState, UUID> {

        @HQL("where userId = :userId and bookId = :bookId")
        Optional<ReaderState> find(UUID userId, UUID bookId);

        @HQL("where userId = :userId")
        List<ReaderState> forUser(UUID userId);
    }
}
