package de.dread.books;

import java.nio.file.Path;

public record StoredFile(Path path, String mediaType, String etag) {
}
