package de.dread.books;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import org.hibernate.annotations.processing.HQL;

import de.dread.friends.FriendshipStatus;
import de.dread.loans.LoanStatus;
import io.quarkus.data.hibernate.ManagedEntity;
import io.quarkus.data.hibernate.ManagedRepository;
import io.quarkus.data.hibernate.WithId;

@Entity
@Table(name = "books")
public class Book extends WithId.AutoUUID implements ManagedEntity.CustomId, ReadingState {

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
    public Integer rating;
    public boolean privateBook;
    public Instant createdAt;
    public Instant updatedAt;
    @Embedded
    public ReadingProgress progress;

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

    public interface Repo extends ManagedRepository.CustomId<Book, UUID> {

        @HQL("where ownerId = :ownerId and sha256 = :sha256")
        Optional<Book> findBySha256(UUID ownerId, String sha256);

        @HQL("where coverType is null")
        List<Book> withoutCover();

        @HQL("where ownerId = :ownerId order by progress.updatedAt desc nulls last, createdAt desc")
        List<Book> listForOwner(UUID ownerId);

        @HQL("where ownerId = :ownerId and not privateBook order by progress.updatedAt desc nulls last, createdAt desc")
        List<Book> sharedBy(UUID ownerId);

        @HQL("""
                select b from Book b where exists (
                    select 1 from Loan l
                    where not b.privateBook and l.borrowerId = :borrowerId and l.status = :status and l.ownerId = b.ownerId
                    and (l.bookId = b.id or l.bookId is null))
                and exists (
                    select 1 from Friendship f where f.status = :friendship
                    and ((f.requesterId = b.ownerId and f.addresseeId = :borrowerId) or (f.requesterId = :borrowerId and f.addresseeId = b.ownerId)))
                order by b.createdAt desc""")
        List<Book> borrowedBy(UUID borrowerId, LoanStatus status, FriendshipStatus friendship);

        @HQL("where id in :ids")
        List<Book> withIds(Collection<UUID> ids);
    }
}
