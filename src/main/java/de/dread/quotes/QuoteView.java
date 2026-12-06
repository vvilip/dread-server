package de.dread.quotes;

import java.time.Instant;
import java.util.UUID;

public record QuoteView(UUID id, UUID bookId, String bookTitle, String bookAuthor, String text, String note,
        String anchor, Integer page, Double percentage, boolean readable, Instant createdAt, Instant updatedAt) {

    static QuoteView of(Quote quote, boolean readable) {
        return new QuoteView(quote.id, quote.bookId, quote.bookTitle, quote.bookAuthor, quote.text, quote.note,
                quote.anchor, quote.page, quote.percentage, readable, quote.createdAt, quote.updatedAt);
    }
}
