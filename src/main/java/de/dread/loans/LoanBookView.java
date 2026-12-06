package de.dread.loans;

import java.util.UUID;

import de.dread.books.BookFormat;

public record LoanBookView(UUID id, String title, String author, BookFormat format, boolean hasCover) {
}
