package de.dread.books;

import jakarta.validation.constraints.Size;

public record BookPatch(@Size(min = 1, max = 500) String title, @Size(max = 500) String author, BookStatus status) {
}
