package de.dread.books;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;

import de.dread.DreadConfig;

@ApplicationScoped
public class BookStorage {

    private final Path root;

    BookStorage(DreadConfig config) {
        this.root = config.storagePath();
    }

    public String sha256(Path file) {
        try (var in = new DigestInputStream(Files.newInputStream(file), MessageDigest.getInstance("SHA-256"))) {
            in.transferTo(OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(in.getMessageDigest().digest());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public Path stage(InputStream source) {
        try {
            Path staged = createStagingFile();
            Files.copy(source, staged, StandardCopyOption.REPLACE_EXISTING);
            return staged;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Path stage(Path source) {
        try {
            Path staged = createStagingFile();
            Files.copy(source, staged, StandardCopyOption.REPLACE_EXISTING);
            return staged;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void commitBook(UUID bookId, Path staged) {
        moveAtomically(staged, bookPath(bookId));
    }

    public void commitCover(UUID bookId, Path staged) {
        moveAtomically(staged, coverPath(bookId));
    }

    public Path bookPath(UUID bookId) {
        return root.resolve(bookId + ".book");
    }

    public Path coverPath(UUID bookId) {
        return root.resolve(bookId + ".cover");
    }

    public Path locationsPath(UUID bookId) {
        return root.resolve(bookId + ".locations");
    }

    public void commitLocations(UUID bookId, byte[] content) throws IOException {
        Path staged = createStagingFile();
        try {
            Files.write(staged, content);
            moveAtomically(staged, locationsPath(bookId));
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    public void delete(UUID bookId) {
        discard(bookPath(bookId));
        discard(coverPath(bookId));
        discard(locationsPath(bookId));
    }

    public void discard(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path createStagingFile() throws IOException {
        Files.createDirectories(root);
        return Files.createTempFile(root, "staging-", ".tmp");
    }

    private void moveAtomically(Path staged, Path target) {
        try {
            Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
