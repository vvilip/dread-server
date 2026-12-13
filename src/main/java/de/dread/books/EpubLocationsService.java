package de.dread.books;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;

import de.dread.common.ApiErrors;
import tools.jackson.databind.ObjectMapper;

@ApplicationScoped
public class EpubLocationsService {

    private static final int MAX_LOCATIONS = 200_000;
    private static final Pattern CFI = Pattern.compile("epubcfi\\([\\w/!:.,;=\\[\\]~^\\-]{1,1000}\\)");

    private final BookService books;
    private final BookStorage storage;
    private final ObjectMapper json;

    EpubLocationsService(BookService books, BookStorage storage, ObjectMapper json) {
        this.books = books;
        this.storage = storage;
        this.json = json;
    }

    public Path locations(UUID userId, UUID bookId) {
        Book book = books.get(userId, bookId).book();
        Path path = storage.locationsPath(book.id);
        if (!Files.isRegularFile(path)) {
            throw ApiErrors.notFound();
        }
        return path;
    }

    public void save(UUID userId, UUID bookId, List<String> locations) {
        Book book = books.get(userId, bookId).book();
        if (book.format != BookFormat.EPUB) {
            throw ApiErrors.of(Status.BAD_REQUEST, "only EPUB books have locations");
        }
        if (locations == null || locations.isEmpty() || locations.size() > MAX_LOCATIONS
                || !locations.stream().allMatch(location -> location != null && CFI.matcher(location).matches())) {
            throw ApiErrors.of(Status.BAD_REQUEST, "locations must be a list of EPUB CFIs");
        }
        try {
            storage.commitLocations(book.id, json.writeValueAsBytes(locations));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
