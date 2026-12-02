package de.dread.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.processing.Find;
import org.hibernate.annotations.processing.HQL;

import io.quarkus.data.hibernate.ManagedEntity;
import io.quarkus.data.hibernate.ManagedRepository;
import io.quarkus.data.hibernate.WithId;

@Entity
@Table(name = "auth_sessions")
public class AuthSession extends WithId.AutoUUID implements ManagedEntity.CustomId {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    public User user;
    public String tokenHash;
    public Instant createdAt;
    public Instant expiresAt;

    public interface Repo extends ManagedRepository.CustomId<AuthSession, UUID> {

        @Find
        Optional<AuthSession> findByTokenHash(String tokenHash);

        @HQL("delete from AuthSession where tokenHash = :tokenHash")
        int deleteByTokenHash(String tokenHash);

        @HQL("delete from AuthSession where expiresAt < :now")
        int deleteExpired(Instant now);
    }
}
