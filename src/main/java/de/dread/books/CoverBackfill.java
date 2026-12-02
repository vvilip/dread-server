package de.dread.books;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

import org.jboss.logging.Logger;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.runtime.StartupEvent;

@ApplicationScoped
public class CoverBackfill {

    private static final Logger LOG = Logger.getLogger(CoverBackfill.class);

    private final Book.Repo books;
    private final BookStorage storage;
    private final CoverExtractor covers;

    CoverBackfill(Book.Repo books, BookStorage storage, CoverExtractor covers) {
        this.books = books;
        this.storage = storage;
        this.covers = covers;
    }

    void onStart(@Observes StartupEvent event) {
        Thread.ofVirtual().name("cover-backfill").start(this::run);
    }

    void run() {
        try {
            List<Book> missing = QuarkusTransaction.requiringNew().call(books::withoutCover);
            int added = 0;
            for (Book book : missing) {
                if (addCover(book)) {
                    added++;
                }
            }
            if (added > 0) {
                LOG.infof("generated %d missing book covers", added);
            }
        } catch (RuntimeException e) {
            LOG.warn("cover backfill failed", e);
        }
    }

    private boolean addCover(Book book) {
        Path file = storage.bookPath(book.id);
        if (!Files.isRegularFile(file)) {
            return false;
        }
        return covers.extract(file, book.format).map(cover -> {
            Path staged = storage.stage(new ByteArrayInputStream(cover.bytes()));
            try {
                QuarkusTransaction.requiringNew().run(() -> {
                    Book current = books.findById(book.id);
                    if (current == null || current.coverType != null) {
                        return;
                    }
                    current.coverType = cover.mediaType();
                    books.flush();
                    storage.commitCover(current.id, staged);
                });
                return true;
            } finally {
                storage.discard(staged);
            }
        }).orElse(false);
    }
}
