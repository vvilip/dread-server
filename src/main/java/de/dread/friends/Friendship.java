package de.dread.friends;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import org.hibernate.annotations.processing.HQL;

import io.quarkus.data.hibernate.ManagedEntity;
import io.quarkus.data.hibernate.ManagedRepository;
import io.quarkus.data.hibernate.WithId;

@Entity
@Table(name = "friendships")
public class Friendship extends WithId.AutoUUID implements ManagedEntity.CustomId {

    public UUID requesterId;
    public UUID addresseeId;
    @Enumerated(EnumType.STRING)
    public FriendshipStatus status;
    public Instant createdAt;
    public Instant acceptedAt;

    static Friendship request(UUID requesterId, UUID addresseeId) {
        var friendship = new Friendship();
        friendship.requesterId = requesterId;
        friendship.addresseeId = addresseeId;
        friendship.status = FriendshipStatus.PENDING;
        friendship.createdAt = Instant.now();
        return friendship;
    }

    void accept() {
        status = FriendshipStatus.ACCEPTED;
        acceptedAt = Instant.now();
    }

    public boolean accepted() {
        return status == FriendshipStatus.ACCEPTED;
    }

    boolean involves(UUID userId) {
        return requesterId.equals(userId) || addresseeId.equals(userId);
    }

    UUID other(UUID userId) {
        return requesterId.equals(userId) ? addresseeId : requesterId;
    }

    public interface Repo extends ManagedRepository.CustomId<Friendship, UUID> {

        @HQL("where (requesterId = :a and addresseeId = :b) or (requesterId = :b and addresseeId = :a)")
        Optional<Friendship> between(UUID a, UUID b);

        @HQL("where requesterId = :userId or addresseeId = :userId order by createdAt")
        List<Friendship> involving(UUID userId);
    }
}
