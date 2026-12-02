package de.dread.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import de.dread.DreadConfig;
import io.quarkus.scheduler.Scheduled;

@ApplicationScoped
public class TokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AuthSession.Repo sessions;
    private final DreadConfig config;

    TokenService(AuthSession.Repo sessions, DreadConfig config) {
        this.sessions = sessions;
        this.config = config;
    }

    @Transactional
    public String issue(User user) {
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        var session = new AuthSession();
        session.user = user;
        session.tokenHash = hash(token);
        session.createdAt = Instant.now();
        session.expiresAt = session.createdAt.plus(config.tokenTtl());
        sessions.persist(session);
        return token;
    }

    @Transactional
    public Optional<UUID> resolve(String token) {
        Instant now = Instant.now();
        return sessions.findByTokenHash(hash(token)).filter(session -> session.expiresAt.isAfter(now)).map(session -> {
            session.expiresAt = now.plus(config.tokenTtl());
            return session.user.id;
        });
    }

    @Transactional
    public void revoke(String token) {
        sessions.deleteByTokenHash(hash(token));
    }

    @Scheduled(every = "6h")
    @Transactional
    void purgeExpired() {
        sessions.deleteExpired(Instant.now());
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
