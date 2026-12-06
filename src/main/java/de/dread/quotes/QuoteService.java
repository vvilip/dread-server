package de.dread.quotes;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import de.dread.books.Book;
import de.dread.books.BookService;
import de.dread.common.ApiErrors;

@ApplicationScoped
public class QuoteService {

    private final Quote.Repo quotes;
    private final BookService books;

    QuoteService(Quote.Repo quotes, BookService books) {
        this.quotes = quotes;
        this.books = books;
    }

    @Transactional
    public List<QuoteView> list(UUID userId, UUID bookId) {
        Set<UUID> readable = books.shelf(userId).stream().map(entry -> entry.book().id).collect(Collectors.toSet());
        List<Quote> found = bookId == null ? quotes.forUser(userId) : quotes.forBook(userId, bookId);
        return found.stream().map(quote -> QuoteView.of(quote, quote.bookId != null && readable.contains(quote.bookId)))
                .toList();
    }

    @Transactional
    public QuoteView save(UUID userId, QuoteBody body) {
        Book book = books.get(userId, body.bookId()).book();
        var quote = new Quote();
        quote.userId = userId;
        quote.bookId = book.id;
        quote.bookTitle = book.title;
        quote.bookAuthor = book.author;
        quote.text = body.text().strip();
        quote.note = blankToNull(body.note());
        quote.anchor = body.anchor();
        quote.page = body.page();
        quote.percentage = body.percentage();
        quote.createdAt = Instant.now();
        quote.updatedAt = quote.createdAt;
        quotes.persist(quote);
        return QuoteView.of(quote, true);
    }

    @Transactional
    public QuoteView updateNote(UUID userId, UUID quoteId, QuotePatch patch) {
        Quote quote = owned(userId, quoteId);
        quote.note = blankToNull(patch.note());
        quote.updatedAt = Instant.now();
        boolean readable = quote.bookId != null
                && books.shelf(userId).stream().anyMatch(entry -> entry.book().id.equals(quote.bookId));
        return QuoteView.of(quote, readable);
    }

    @Transactional
    public void delete(UUID userId, UUID quoteId) {
        quotes.delete(owned(userId, quoteId));
    }

    private Quote owned(UUID userId, UUID quoteId) {
        Quote quote = quotes.findById(quoteId);
        if (quote == null || !quote.userId.equals(userId)) {
            throw ApiErrors.notFound();
        }
        return quote;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
