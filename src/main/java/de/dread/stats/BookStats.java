package de.dread.stats;

import java.time.Instant;
import java.util.UUID;

import de.dread.books.BookStatus;

public record BookStats(UUID bookId, String title, String author, BookStatus status, Instant finishedAt, long pages,
        long seconds, Double pagesPerHour) {
}
