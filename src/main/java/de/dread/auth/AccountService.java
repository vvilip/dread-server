package de.dread.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response.Status;

import org.hibernate.exception.ConstraintViolationException;

import de.dread.DreadConfig;
import de.dread.common.ApiErrors;
import io.quarkus.elytron.security.common.BcryptUtil;
import io.quarkus.narayana.jta.QuarkusTransaction;

@ApplicationScoped
public class AccountService {

    private static final String DUMMY_HASH = BcryptUtil.bcryptHash("dread-timing-equalizer");

    private final User.Repo users;
    private final DreadConfig config;

    AccountService(User.Repo users, DreadConfig config) {
        this.users = users;
        this.config = config;
    }

    @Transactional
    public boolean registrationOpen() {
        return config.registrationOpen() || users.countAll() == 0;
    }

    @Transactional
    public boolean registrationRequiresCode() {
        return requiresCode(users.countAll() == 0);
    }

    public User register(Registration registration) {
        Credentials credentials = registration.credentials();
        String username = normalize(credentials.username());
        String passwordHash = BcryptUtil.bcryptHash(credentials.password());
        try {
            return QuarkusTransaction.requiringNew().call(() -> {
                boolean bootstrap = users.countAll() == 0;
                if (!bootstrap && !config.registrationOpen()) {
                    throw ApiErrors.of(Status.FORBIDDEN, "registration is closed");
                }
                if (requiresCode(bootstrap) && !codeMatches(registration.registrationCode())) {
                    throw ApiErrors.of(Status.FORBIDDEN, "invalid registration code");
                }
                if (users.findByUsername(username).isPresent()) {
                    throw usernameTaken();
                }
                var user = User.create(username, passwordHash);
                users.persistAndFlush(user);
                return user;
            });
        } catch (PersistenceException e) {
            if (e instanceof ConstraintViolationException || e.getCause() instanceof ConstraintViolationException) {
                throw usernameTaken();
            }
            throw e;
        }
    }

    @Transactional
    public Optional<User> authenticate(Credentials credentials) {
        Optional<User> user = users.findByUsername(normalize(credentials.username()));
        boolean matches = BcryptUtil.matches(credentials.password(), user.map(u -> u.passwordHash).orElse(DUMMY_HASH));
        return user.filter(u -> matches);
    }

    private boolean requiresCode(boolean bootstrap) {
        return !bootstrap && config.registrationOpen()
                && config.registrationCode().filter(code -> !code.isBlank()).isPresent();
    }

    private boolean codeMatches(String supplied) {
        if (supplied == null) {
            return false;
        }
        byte[] expected = config.registrationCode().orElse("").strip().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, supplied.strip().getBytes(StandardCharsets.UTF_8));
    }

    private static String normalize(String username) {
        return username.toLowerCase(Locale.ROOT);
    }

    private static WebApplicationException usernameTaken() {
        return ApiErrors.of(Status.CONFLICT, "username already taken");
    }

    @Transactional
    public User get(UUID id) {
        return Optional.ofNullable(users.findById(id)).orElseThrow(ApiErrors::notFound);
    }
}
