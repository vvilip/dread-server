package de.dread.auth;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import org.hibernate.annotations.processing.Find;
import org.hibernate.annotations.processing.HQL;

import io.quarkus.data.hibernate.ManagedEntity;
import io.quarkus.data.hibernate.ManagedRepository;
import io.quarkus.data.hibernate.WithId;

@Entity
@Table(name = "users")
public class User extends WithId.AutoUUID implements ManagedEntity.CustomId {

    public String username;
    public String passwordHash;
    public Instant createdAt;

    public static User create(String username, String passwordHash) {
        var user = new User();
        user.username = username;
        user.passwordHash = passwordHash;
        user.createdAt = Instant.now();
        return user;
    }

    public interface Repo extends ManagedRepository.CustomId<User, UUID> {

        @Find
        Optional<User> findByUsername(String username);

        @HQL("where id in :ids")
        List<User> withIds(Collection<UUID> ids);

        @HQL("select count(*) from User")
        long countAll();
    }
}
