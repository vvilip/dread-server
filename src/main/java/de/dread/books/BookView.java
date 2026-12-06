package de.dread.books;

import java.time.Instant;
import java.util.UUID;

import de.dread.auth.UserView;

public record BookView(UUID id, String title, String author, BookFormat format, long sizeBytes, String sha256,
        boolean hasCover, BookStatus status, Instant finishedAt, Integer pageCount, Instant createdAt,
        Instant updatedAt, ProgressView progress, UserView owner) {

    static BookView of(ShelfEntry entry, UserView owner) {
        Book book = entry.book();
        ReadingState state = entry.state();
        return new BookView(book.id, book.title, book.author, book.format, book.sizeBytes, book.sha256,
                book.coverType != null, state.shelfStatus(), state.finishedTime(), book.pageCount, book.createdAt,
                book.updatedAt, state.hasProgress() ? ProgressView.of(state.currentProgress()) : null,
                entry.owned() ? null : owner);
    }
}
