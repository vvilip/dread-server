package de.dread.books;

public record ShelfEntry(Book book, ReadingState state, boolean owned) {
}
