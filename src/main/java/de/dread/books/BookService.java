package de.dread.books;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response.Status;

import org.hibernate.exception.ConstraintViolationException;

import de.dread.auth.User;
import de.dread.auth.UserView;
import de.dread.common.ApiErrors;
import de.dread.friends.Friendship;
import de.dread.friends.FriendshipStatus;
import de.dread.loans.Loan;
import de.dread.loans.LoanStatus;
import de.dread.stats.ReadingActivityRecorder;
import io.quarkus.narayana.jta.QuarkusTransaction;

@ApplicationScoped
public class BookService {

    static final int MAX_TEXT_LENGTH = 500;
    private static final Duration ALLOWED_CLOCK_SKEW = Duration.ofMinutes(5);

    private static final Comparator<ShelfEntry> LAST_READ_FIRST = Comparator
            .comparing((ShelfEntry entry) -> entry.state().hasProgress() ? entry.state().currentProgress().updatedAt
                    : null, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(entry -> entry.book().createdAt, Comparator.reverseOrder());

    private final Book.Repo books;
    private final ReaderState.Repo readerStates;
    private final Loan.Repo loans;
    private final Friendship.Repo friendships;
    private final User.Repo users;
    private final BookStorage storage;
    private final ReadingActivityRecorder activity;
    private final CoverExtractor covers;

    BookService(Book.Repo books, ReaderState.Repo readerStates, Loan.Repo loans, Friendship.Repo friendships,
            User.Repo users, BookStorage storage, ReadingActivityRecorder activity, CoverExtractor covers) {
        this.books = books;
        this.readerStates = readerStates;
        this.loans = loans;
        this.friendships = friendships;
        this.users = users;
        this.storage = storage;
        this.activity = activity;
        this.covers = covers;
    }

    @Transactional
    public List<ShelfEntry> shelf(UUID userId) {
        Map<UUID, ReaderState> states = readerStates.forUser(userId).stream()
                .collect(Collectors.toMap(state -> state.bookId, Function.identity()));
        Stream<ShelfEntry> owned = books.listForOwner(userId).stream().map(book -> new ShelfEntry(book, book, true));
        Stream<ShelfEntry> borrowed = books.borrowedBy(userId, LoanStatus.ACTIVE, FriendshipStatus.ACCEPTED).stream()
                .map(book -> new ShelfEntry(book, Optional.<ReadingState> ofNullable(states.get(book.id))
                        .orElseGet(() -> ReaderState.fresh(userId, book.id)), false));
        return Stream.concat(owned, borrowed).sorted(LAST_READ_FIRST).toList();
    }

    @Transactional
    public List<BookView> views(List<ShelfEntry> entries) {
        List<UUID> ownerIds = entries.stream().filter(entry -> !entry.owned()).map(entry -> entry.book().ownerId)
                .distinct().toList();
        Map<UUID, UserView> owners = ownerIds.isEmpty() ? Map.of()
                : users.withIds(ownerIds).stream().collect(Collectors.toMap(user -> user.id, UserView::of));
        return entries.stream().map(entry -> BookView.of(entry, owners.get(entry.book().ownerId))).toList();
    }

    public BookView view(ShelfEntry entry) {
        return views(List.of(entry)).getFirst();
    }

    @Transactional
    public ShelfEntry get(UUID userId, UUID bookId) {
        return readable(userId, bookId, false);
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
    public ShelfEntry patch(UUID userId, UUID bookId, BookPatch patch) {
        ShelfEntry entry = readable(userId, bookId, true);
        if (!entry.owned() && (patch.title() != null || patch.author() != null || patch.privateBook() != null)) {
            throw onlyOwner();
        }
        if (patch.status() != null && patch.status() != entry.state().shelfStatus()) {
            entry.state().changeStatus(patch.status());
        }
        if (patch.rating() != null) {
            entry.state().rate(patch.rating() == 0 ? null : patch.rating());
        }
        if (entry.owned()) {
            rename(entry.book(), patch);
            share(entry.book(), patch.privateBook());
        }
        return entry;
    }

    private void share(Book book, Boolean privateBook) {
        if (privateBook == null || privateBook == book.privateBook) {
            return;
        }
        book.privateBook = privateBook;
        if (privateBook) {
            loans.deleteForBook(book.id);
        }
    }

    private static void rename(Book book, BookPatch patch) {
        if (patch.title() != null) {
            book.title = patch.title().strip();
        }
        if (patch.author() != null) {
            book.author = blankToNull(patch.author());
        }
        book.updatedAt = Instant.now();
    }

    public void delete(UUID ownerId, UUID bookId) {
        UUID deleted = QuarkusTransaction.requiringNew().call(() -> {
            Book book = owned(ownerId, bookId);
            books.delete(book);
            return book.id;
        });
        storage.delete(deleted);
    }

    @Transactional
    public StoredFile file(UUID userId, UUID bookId) {
        Book book = readable(userId, bookId, false).book();
        return existing(new StoredFile(storage.bookPath(book.id), book.format.mediaType(), book.sha256));
    }

    @Transactional
    public StoredFile cover(UUID userId, UUID bookId) {
        Book book = books.findById(bookId);
        if (book == null || !book.ownerId.equals(userId) && (book.privateBook || !areFriends(userId, book.ownerId))) {
            throw ApiErrors.notFound();
        }
        if (book.coverType == null) {
            throw ApiErrors.notFound();
        }
        return existing(new StoredFile(storage.coverPath(book.id), book.coverType, null));
    }

    public void replaceCover(UUID ownerId, UUID bookId, InputStream image) {
        QuarkusTransaction.requiringNew().run(() -> owned(ownerId, bookId));
        Path staged = storage.stage(image);
        try {
            String coverType = CoverTypes.sniff(staged).orElseThrow(
                    () -> ApiErrors.of(Status.UNSUPPORTED_MEDIA_TYPE, "cover must be a jpeg, png or webp image"));
            QuarkusTransaction.requiringNew().run(() -> {
                Book book = owned(ownerId, bookId);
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
    public ProgressView progress(UUID userId, UUID bookId) {
        ReadingState state = readable(userId, bookId, false).state();
        if (!state.hasProgress()) {
            throw ApiErrors.notFound();
        }
        return ProgressView.of(state.currentProgress());
    }

    @Transactional
    public ProgressUpdate updateProgress(UUID userId, UUID bookId, ProgressView incoming) {
        if (incoming.updatedAt().isAfter(Instant.now().plus(ALLOWED_CLOCK_SKEW))) {
            throw ApiErrors.of(Status.BAD_REQUEST, "updatedAt lies in the future");
        }
        if (incoming.page() != null && incoming.totalPages() != null && incoming.page() > incoming.totalPages()) {
            throw ApiErrors.of(Status.BAD_REQUEST, "page must not exceed totalPages");
        }
        ShelfEntry entry = readable(userId, bookId, true);
        ReadingState state = entry.state();
        if (state.hasProgress() && state.currentProgress().updatedAt.isAfter(incoming.updatedAt())) {
            return new ProgressUpdate(ProgressView.of(state.currentProgress()), false);
        }
        if (state.hasProgress() && !Boolean.TRUE.equals(incoming.jumped())) {
            activity.record(userId, bookId, creditedBaseline(state), state.currentProgress().updatedAt, incoming.page(),
                    incoming.updatedAt());
        }
        if (incoming.page() != null) {
            state.reachPage(incoming.page());
        }
        state.recordProgress(incoming.toEntity());
        if (incoming.totalPages() != null && entry.owned()) {
            entry.book().pageCount = incoming.totalPages();
        }
        if (state.shelfStatus() == BookStatus.PLANNED) {
            state.changeStatus(BookStatus.READING);
        }
        return new ProgressUpdate(incoming, true);
    }

    private ShelfEntry readable(UUID userId, UUID bookId, boolean forUpdate) {
        Book book = forUpdate ? books.getSession().find(Book.class, bookId, LockModeType.PESSIMISTIC_WRITE)
                : books.findById(bookId);
        if (book == null) {
            throw ApiErrors.notFound();
        }
        if (book.ownerId.equals(userId)) {
            return new ShelfEntry(book, book, true);
        }
        if (book.privateBook || loans.countGranting(userId, book.ownerId, book.id, LoanStatus.ACTIVE,
                FriendshipStatus.ACCEPTED) == 0) {
            throw ApiErrors.notFound();
        }
        ReaderState state = readerStates.find(userId, book.id).orElseGet(() -> {
            if (!forUpdate) {
                return ReaderState.fresh(userId, book.id);
            }
            ReaderState created = ReaderState.fresh(userId, book.id);
            readerStates.persist(created);
            return created;
        });
        return new ShelfEntry(book, state, false);
    }

    private Book owned(UUID ownerId, UUID bookId) {
        ShelfEntry entry = readable(ownerId, bookId, false);
        if (!entry.owned()) {
            throw onlyOwner();
        }
        return entry.book();
    }

    private boolean areFriends(UUID a, UUID b) {
        return friendships.between(a, b).filter(Friendship::accepted).isPresent();
    }

    private static WebApplicationException onlyOwner() {
        return ApiErrors.of(Status.FORBIDDEN, "only the owner can change this book");
    }

    private static Integer creditedBaseline(ReadingState state) {
        Integer previous = state.currentProgress().page;
        if (previous == null || state.furthestPageRead() == null) {
            return previous;
        }
        return Math.max(previous, state.furthestPageRead());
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
