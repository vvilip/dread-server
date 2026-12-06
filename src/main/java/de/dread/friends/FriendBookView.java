package de.dread.friends;

import java.util.UUID;

import de.dread.books.BookFormat;

public record FriendBookView(UUID id, String title, String author, BookFormat format, boolean hasCover,
        Integer pageCount, LendingState access) {
}
