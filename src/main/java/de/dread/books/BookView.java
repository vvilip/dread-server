package de.dread.books;

import java.time.Instant;
import java.util.UUID;

public record BookView(UUID id, String title, String author, BookFormat format, long sizeBytes, String sha256,
        boolean hasCover, BookStatus status, Instant finishedAt, Integer pageCount, Instant createdAt,
        Instant updatedAt, ProgressView progress) {

    static BookView of(Book book) {
        return new BookView(book.id, book.title, book.author, book.format, book.sizeBytes, book.sha256,
                book.coverType != null, book.status, book.finishedAt, book.pageCount, book.createdAt, book.updatedAt,
                book.hasProgress() ? ProgressView.of(book.progress) : null);
    }
}
