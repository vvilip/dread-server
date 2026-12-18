package de.dread.loans;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import org.hibernate.annotations.processing.HQL;

import de.dread.friends.FriendshipStatus;
import io.quarkus.data.hibernate.ManagedEntity;
import io.quarkus.data.hibernate.ManagedRepository;
import io.quarkus.data.hibernate.WithId;

@Entity
@Table(name = "loans")
public class Loan extends WithId.AutoUUID implements ManagedEntity.CustomId {

    public UUID ownerId;
    public UUID borrowerId;
    public UUID bookId;
    @Enumerated(EnumType.STRING)
    public LoanStatus status;
    public Instant createdAt;
    public Instant acceptedAt;

    static Loan request(UUID ownerId, UUID borrowerId, UUID bookId) {
        var loan = new Loan();
        loan.ownerId = ownerId;
        loan.borrowerId = borrowerId;
        loan.bookId = bookId;
        loan.status = LoanStatus.PENDING;
        loan.createdAt = Instant.now();
        return loan;
    }

    void accept() {
        status = LoanStatus.ACTIVE;
        acceptedAt = Instant.now();
    }

    public boolean active() {
        return status == LoanStatus.ACTIVE;
    }

    public interface Repo extends ManagedRepository.CustomId<Loan, UUID> {

        @HQL("where ownerId = :userId or borrowerId = :userId order by createdAt desc")
        List<Loan> involving(UUID userId);

        @HQL("where borrowerId = :borrowerId and ownerId = :ownerId")
        List<Loan> fromOwner(UUID borrowerId, UUID ownerId);

        @HQL("where borrowerId = :borrowerId and bookId = :bookId")
        Optional<Loan> forBook(UUID borrowerId, UUID bookId);

        @HQL("where borrowerId = :borrowerId and ownerId = :ownerId and bookId is null")
        Optional<Loan> forLibrary(UUID borrowerId, UUID ownerId);

        @HQL("""
                select count(*) from Loan l
                where l.borrowerId = :borrowerId and l.ownerId = :ownerId and l.status = :status
                and (l.bookId = :bookId or l.bookId is null)
                and exists (
                    select 1 from Friendship f where f.status = :friendship
                    and ((f.requesterId = :ownerId and f.addresseeId = :borrowerId) or (f.requesterId = :borrowerId and f.addresseeId = :ownerId)))""")
        long countGranting(UUID borrowerId, UUID ownerId, UUID bookId, LoanStatus status, FriendshipStatus friendship);

        @HQL("delete from Loan where (ownerId = :a and borrowerId = :b) or (ownerId = :b and borrowerId = :a)")
        int deleteBetween(UUID a, UUID b);

        @HQL("delete from Loan where bookId = :bookId")
        int deleteForBook(UUID bookId);
    }
}
