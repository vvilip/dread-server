package de.dread.books;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.core.Response.Status;

import org.hibernate.exception.ConstraintViolationException;

import de.dread.common.ApiErrors;
import de.dread.stats.ReadingActivityRecorder;
import io.quarkus.narayana.jta.QuarkusTransaction;

@ApplicationScoped
public class BookService {

    static final int MAX_TEXT_LENGTH = 500;
    private static final Duration ALLOWED_CLOCK_SKEW = Duration.ofMinutes(5);

    private final Book.Repo books;
    private final BookStorage storage;
    private final ReadingActivityRecorder activity;
    private final CoverExtractor covers;

    BookService(Book.Repo books, BookStorage storage, ReadingActivityRecorder activity, CoverExtractor covers) {
        this.books = books;
        this.storage = storage;
        this.activity = activity;
        this.covers = covers;
    }

    @Transactional
    public List<Book> list(UUID ownerId) {
        return books.listForOwner(ownerId);
    }

    @Transactional
    public Book get(UUID ownerId, UUID bookId) {
        return books.findOwned(bookId, ownerId).orElseThrow(ApiErrors::notFound);
    }

    public UploadResult upload(UUID ownerId, BookUpload upload) {
        if (upload.file == null) {
            throw ApiErrors.of(Status.BAD_REQUEST, "file is required");
        }
        String title = Optional.ofNullable(blankToNull(upload.title))
                .orElseGet(() -> titleFrom(upload.file.fileName()));
        String author = blankToNull(upload.author);
        requireMaxLength(title, "title");
        requireMaxLength(author, "author");

        Path file = upload.file.uploadedFile();
        String sha256 = storage.sha256(file);
        Optional<Book> existing = findBySha256(ownerId, sha256);
        if (existing.isPresent()) {
            return new UploadResult(existing.get(), false);
        }
        BookFormat format = detect(file).orElseThrow(
                () -> ApiErrors.of(Status.UNSUPPORTED_MEDIA_TYPE, "only PDF and EPUB files are supported"));
        Optional<String> uploadedType = Optional.ofNullable(upload.cover)
                .flatMap(cover -> CoverTypes.sniff(cover.uploadedFile()));
        Optional<ExtractedCover> extracted = uploadedType.isPresent() ? Optional.empty() : covers.extract(file, format);
        Optional<String> coverType = uploadedType.or(() -> extracted.map(ExtractedCover::mediaType));

        Path stagedBook = storage.stage(file);
        Optional<Path> stagedCover = uploadedType.isPresent() ? Optional.of(storage.stage(upload.cover.uploadedFile()))
                : extracted.map(cover -> storage.stage(new ByteArrayInputStream(cover.bytes())));
        try {
            Book book = QuarkusTransaction.requiringNew().call(() -> {
                var created = new Book();
                created.ownerId = ownerId;
                created.title = title;
                created.author = author;
                created.format = format;
                created.sizeBytes = upload.file.size();
                created.sha256 = sha256;
                created.coverType = coverType.orElse(null);
                created.createdAt = Instant.now();
                created.updatedAt = created.createdAt;
                books.persistAndFlush(created);
                storage.commitBook(created.id, stagedBook);
                stagedCover.ifPresent(cover -> storage.commitCover(created.id, cover));
                return created;
            });
            return new UploadResult(book, true);
        } catch (PersistenceException e) {
            if (!(e instanceof ConstraintViolationException)
                    && !(e.getCause() instanceof ConstraintViolationException)) {
                throw e;
            }
            return findBySha256(ownerId, sha256).map(book -> new UploadResult(book, false)).orElseThrow(() -> e);
        } finally {
            storage.discard(stagedBook);
            stagedCover.ifPresent(storage::discard);
        }
    }

    @Transactional
    public Book patch(UUID ownerId, UUID bookId, BookPatch patch) {
        Book book = lockOwned(ownerId, bookId);
        if (patch.title() != null) {
            book.title = patch.title().strip();
        }
        if (patch.author() != null) {
            book.author = blankToNull(patch.author());
        }
        if (patch.status() != null && patch.status() != book.status) {
            book.status = patch.status();
            book.finishedAt = patch.status() == BookStatus.DONE ? Instant.now() : null;
        }
        book.updatedAt = Instant.now();
        return book;
    }

    public void delete(UUID ownerId, UUID bookId) {
        UUID deleted = QuarkusTransaction.requiringNew().call(() -> {
            Book book = get(ownerId, bookId);
            books.delete(book);
            return book.id;
        });
        storage.delete(deleted);
    }

    @Transactional
    public StoredFile file(UUID ownerId, UUID bookId) {
        Book book = get(ownerId, bookId);
        return existing(new StoredFile(storage.bookPath(book.id), book.format.mediaType(), book.sha256));
    }

    @Transactional
    public StoredFile cover(UUID ownerId, UUID bookId) {
        Book book = get(ownerId, bookId);
        if (book.coverType == null) {
            throw ApiErrors.notFound();
        }
        return existing(new StoredFile(storage.coverPath(book.id), book.coverType, null));
    }

    public void replaceCover(UUID ownerId, UUID bookId, InputStream image) {
        get(ownerId, bookId);
        Path staged = storage.stage(image);
        try {
            String coverType = CoverTypes.sniff(staged).orElseThrow(
                    () -> ApiErrors.of(Status.UNSUPPORTED_MEDIA_TYPE, "cover must be a jpeg, png or webp image"));
            QuarkusTransaction.requiringNew().run(() -> {
                Book book = get(ownerId, bookId);
                book.coverType = coverType;
                book.updatedAt = Instant.now();
                books.flush();
                storage.commitCover(book.id, staged);
            });
        } finally {
            storage.discard(staged);
        }
    }

    @Transactional
    public ProgressView progress(UUID ownerId, UUID bookId) {
        Book book = get(ownerId, bookId);
        if (!book.hasProgress()) {
            throw ApiErrors.notFound();
        }
        return ProgressView.of(book.progress);
    }

    @Transactional
    public ProgressUpdate updateProgress(UUID ownerId, UUID bookId, ProgressView incoming) {
        if (incoming.updatedAt().isAfter(Instant.now().plus(ALLOWED_CLOCK_SKEW))) {
            throw ApiErrors.of(Status.BAD_REQUEST, "updatedAt lies in the future");
        }
        if (incoming.page() != null && incoming.totalPages() != null && incoming.page() > incoming.totalPages()) {
            throw ApiErrors.of(Status.BAD_REQUEST, "page must not exceed totalPages");
        }
        Book book = lockOwned(ownerId, bookId);
        if (book.hasProgress() && book.progress.updatedAt.isAfter(incoming.updatedAt())) {
            return new ProgressUpdate(ProgressView.of(book.progress), false);
        }
        if (book.hasProgress() && !Boolean.TRUE.equals(incoming.jumped())) {
            activity.record(ownerId, book.id, creditedBaseline(book), book.progress.updatedAt, incoming.page(),
                    incoming.updatedAt());
        }
        if (incoming.page() != null && (book.furthestPage == null || incoming.page() > book.furthestPage)) {
            book.furthestPage = incoming.page();
        }
        book.progress = incoming.toEntity();
        if (incoming.totalPages() != null) {
            book.pageCount = incoming.totalPages();
        }
        if (book.status == BookStatus.PLANNED) {
            book.status = BookStatus.READING;
        }
        return new ProgressUpdate(incoming, true);
    }

    private Book lockOwned(UUID ownerId, UUID bookId) {
        Book book = books.getSession().find(Book.class, bookId, LockModeType.PESSIMISTIC_WRITE);
        if (book == null || !book.ownerId.equals(ownerId)) {
            throw ApiErrors.notFound();
        }
        return book;
    }

    private static Integer creditedBaseline(Book book) {
        Integer previous = book.progress.page;
        if (previous == null || book.furthestPage == null) {
            return previous;
        }
        return Math.max(previous, book.furthestPage);
    }

    private Optional<Book> findBySha256(UUID ownerId, String sha256) {
        return QuarkusTransaction.requiringNew().call(() -> books.findBySha256(ownerId, sha256));
    }

    private static StoredFile existing(StoredFile file) {
        if (!Files.isRegularFile(file.path())) {
            throw ApiErrors.notFound();
        }
        return file;
    }

    private static Optional<BookFormat> detect(Path file) {
        try {
            return FormatDetector.detect(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void requireMaxLength(String value, String field) {
        if (value != null && value.length() > MAX_TEXT_LENGTH) {
            throw ApiErrors.of(Status.BAD_REQUEST, field + " must be at most " + MAX_TEXT_LENGTH + " characters");
        }
    }

    private static String titleFrom(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "Untitled";
        }
        String name = fileName.substring(Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\')) + 1);
        int dot = name.lastIndexOf('.');
        String title = (dot > 0 ? name.substring(0, dot) : name).replace('\0', ' ').strip();
        return title.isEmpty() ? "Untitled" : title;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
